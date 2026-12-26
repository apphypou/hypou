"""J44 sterile tranche metadata/source guard. No database/network access or SQL generation."""
import hashlib
import json
from pathlib import Path
import os
import re
import stat
import sys

SOURCE = "d0c18bde135f7a9eb674ad1a1eaec3567e40676b"
MANIFEST = "b510b4c63796e1d36c28dd352d6d5161d8877d24a04ed53ac4cbbd223dd6fff9"
FILES = [
    ("supabase/migrations/20260222031506_.sql", 1592, "a6512b592fc65a00a85ac123ab7730cede995d861f1560ad620d169594645b9d", "execute"),
    ("supabase/migrations/20260222031508_0d24b62e-2e3f-40e2-adf6-b24eb50404df.sql", 1590, "b3dac7d650a01df34c0ec20dd6cf3e58ae05e526e2f6f2a5bdf38fe324106ea4", "omit_duplicate_1"),
    ("supabase/migrations/20260222065619_.sql", 9090, "f831e5748963a59d9cf61aa855df3b9723784be0e6be0566bc324ec07e4f4f89", "execute"),
    ("supabase/migrations/20260222065621_5a84a063-6121-4846-b095-d757e7f55378.sql", 9088, "c39ab80b021900a1fcdec92fa339e8c66e70a8e35c0a1d0221463cf9515493a8", "omit_duplicate_3"),
]
TOOLS = {".github/hypou-disposable-backend/j44d-app-tranche.sh", ".github/hypou-disposable-backend/j44-app-check.py"}

def verify_sources(root: Path):
    """Exact sparse checkout only: no extra app files, config/seeds or symlinks."""
    expected = {f[0] for f in FILES} | TOOLS
    allowed_dirs = {str(parent) for path in expected for parent in Path(path).parents if str(parent) != "."}
    seen = set()
    for here, dirs, files in os.walk(root, followlinks=False):
        rel = Path(here).relative_to(root)
        if rel == Path(".") and ".git" in dirs:
            gitdir = root / ".git"
            assert gitdir.is_dir() and not gitdir.is_symlink()
            dirs.remove(".git")
        for name in dirs:
            p = Path(here) / name
            assert str(p.relative_to(root)) in allowed_dirs and p.is_dir() and not p.is_symlink()
        for name in files:
            p = Path(here) / name
            path = str(p.relative_to(root)); assert path in expected and path not in seen
            assert stat.S_ISREG(p.lstat().st_mode) and not p.is_symlink()
            seen.add(path)
    assert seen == expected
    assert [x[0] for x in FILES] == sorted(x[0] for x in FILES)
    for path, size, digest, _ in FILES:
        data = (root / path).read_bytes()
        assert len(data) == size and hashlib.sha256(data).hexdigest() == digest

# Each expected column tuple: PostgreSQL type, not-null bool, literal default.
UUID_ID = ("uuid", True, "gen_random_uuid()")
UUID_NN = ("uuid", True, None)
TEXT = ("text", False, None)
TEXT_NN = ("text", True, None)
TIME_NN = ("timestamp with time zone", True, "now()")
TIME = ("timestamp with time zone", False, None)
def integer(n): return ("integer", True, str(n))
def text_default(s, nn=True): return ("text", nn, f"'{s}'::text")
PROFILE = {"id": UUID_ID, "user_id": UUID_NN, "display_name": TEXT, "avatar_url": TEXT, "bio": TEXT, "location": TEXT, "created_at": TIME_NN, "updated_at": TIME_NN}
COLUMNS = {
 "profiles": dict(PROFILE, subscription_tier=text_default("free"), subscription_expires_at=TIME, onboarding_completed=("boolean",True,"false"), phone=TEXT),
 "user_categories": {"id":UUID_ID,"user_id":UUID_NN,"category":TEXT_NN,"created_at":TIME_NN},
 "items": {"id":UUID_ID,"user_id":UUID_NN,"name":TEXT_NN,"description":TEXT,"category":TEXT_NN,"market_value":integer(0),"condition":text_default("used",False),"location":TEXT,"margin_up":integer(15),"margin_down":integer(10),"status":text_default("active"),"created_at":TIME_NN,"updated_at":TIME_NN},
 "item_images": {"id":UUID_ID,"item_id":UUID_NN,"image_url":TEXT_NN,"position":integer(0),"created_at":TIME_NN},
 "swipes": {"id":UUID_ID,"swiper_id":UUID_NN,"item_id":UUID_NN,"direction":TEXT_NN,"created_at":TIME_NN},
 "matches": {"id":UUID_ID,"item_a_id":UUID_NN,"item_b_id":UUID_NN,"user_a_id":UUID_NN,"user_b_id":UUID_NN,"status":text_default("pending"),"created_at":TIME_NN,"updated_at":TIME_NN},
 "conversations": {"id":UUID_ID,"match_id":UUID_NN,"created_at":TIME_NN},
 "messages": {"id":UUID_ID,"conversation_id":UUID_NN,"sender_id":UUID_NN,"content":TEXT_NN,"read_at":TIME,"created_at":TIME_NN},
}

# Polcmd, USING, WITH CHECK. pg_get_expr pretty-printing only: normalize
# whitespace/parentheses in these tiny source expressions (only pure AND or OR,
# no mixed boolean precedence), strip public qualification for exact helpers.
def norm(x):
    if x is None: return None
    x = re.sub(r"\bpublic\.(is_item_owner|is_match_participant|is_conversation_participant)\b", r"\1", x)
    return re.sub(r"[\s()]", "", x)

def policy(cmd, qual=None, check=None): return (cmd, norm(qual), norm(check))
OWN = "auth.uid() = user_id"
PARTICIPANT = "auth.uid() = user_a_id OR auth.uid() = user_b_id"
OWNER_ITEM = "is_item_owner(item_id)"
CONVERSATION = "is_conversation_participant(conversation_id)"
POLICIES = {
 "profiles": {"Profiles are viewable by everyone":policy("r","true"), "Users can insert their own profile":policy("a",check=OWN), "Users can update their own profile":policy("w",OWN)},
 "user_categories": {"Users can view own categories":policy("r",OWN), "Users can insert own categories":policy("a",check=OWN), "Users can delete own categories":policy("d",OWN)},
 "items": {"Anyone can view active items":policy("r","status = 'active'::text OR "+OWN),"Users can insert own items":policy("a",check=OWN),"Users can update own items":policy("w",OWN),"Users can delete own items":policy("d",OWN)},
 "item_images": {"Anyone can view item images":policy("r","true"),"Item owner can insert images":policy("a",check=OWNER_ITEM),"Item owner can update images":policy("w",OWNER_ITEM),"Item owner can delete images":policy("d",OWNER_ITEM)},
 "swipes": {"Users can view own swipes":policy("r","auth.uid() = swiper_id"),"Users can insert own swipes":policy("a",check="auth.uid() = swiper_id")},
 "matches": {"Participants can view matches":policy("r",PARTICIPANT),"Participants can update matches":policy("w",PARTICIPANT)},
 "conversations": {"Match participants can view conversations":policy("r","is_match_participant(match_id)")},
 "messages": {"Participants can view messages":policy("r",CONVERSATION),"Participants can send messages":policy("a",check=CONVERSATION+" AND auth.uid() = sender_id")},
}
AVATAR = "bucket_id = 'avatars'::text"
ITEM_IMAGE = "bucket_id = 'item-images'::text"
FOLDER = " AND auth.uid()::text = (storage.foldername(name))[1]"
STORAGE_POLICIES = {
 "Avatar images are publicly accessible":policy("r",AVATAR),"Users can upload own avatar":policy("a",check=AVATAR+FOLDER),"Users can update own avatar":policy("w",AVATAR+FOLDER),"Users can delete own avatar":policy("d",AVATAR+FOLDER),
 "Item images are publicly accessible":policy("r",ITEM_IMAGE),"Users can upload item images":policy("a",check=ITEM_IMAGE+FOLDER),"Users can update item images":policy("w",ITEM_IMAGE+FOLDER),"Users can delete item images":policy("d",ITEM_IMAGE+FOLDER),
}

FKS = {
 "profiles": {"user_id": ("auth", "users")}, "user_categories":{"user_id":("auth","users")}, "items":{"user_id":("auth","users")},
 "item_images":{"item_id":("public","items")}, "swipes":{"swiper_id":("auth","users"),"item_id":("public","items")},
 "matches":{"item_a_id":("public","items"),"item_b_id":("public","items"),"user_a_id":("auth","users"),"user_b_id":("auth","users")},
 "conversations":{"match_id":("public","matches")}, "messages":{"conversation_id":("public","conversations"),"sender_id":("auth","users")}
}
UNIQUES={"profiles":("user_id",),"user_categories":("user_id","category"),"swipes":("swiper_id","item_id"),"conversations":("match_id",)}
APP_INDEXES={"idx_items_user_id":("items","user_id"),"idx_items_status":("items","status"),"idx_swipes_swiper_id":("swipes","swiper_id"),"idx_swipes_item_id":("swipes","item_id"),"idx_matches_user_a":("matches","user_a_id"),"idx_matches_user_b":("matches","user_b_id"),"idx_messages_conversation":("messages","conversation_id"),"idx_item_images_item":("item_images","item_id")}
FUNCS = {"handle_new_user":("plpgsql","trigger",0,True,"v"),"update_updated_at_column":("plpgsql","trigger",0,False,"v"),"is_item_owner":("sql","boolean",1,True,"s"),"is_match_participant":("sql","boolean",1,True,"s"),"is_conversation_participant":("sql","boolean",1,True,"s")}
TRIGGERS={"on_auth_user_created":("auth","users",5,"handle_new_user"),"update_profiles_updated_at":("public","profiles",19,"update_updated_at_column"),"update_items_updated_at":("public","items",19,"update_updated_at_column"),"update_matches_updated_at":("public","matches",19,"update_updated_at_column")}

# Compare exact fixed metadata shape. All rows returned by bounded read-only
# catalog query, not user data. Caller checks underlying source bytes separately.
metadata_stage="metadata_input"
def verify_metadata(metadata, phase):
    global metadata_stage
    metadata_stage="metadata_owner"
    first=phase==1
    tables={"profiles"} if first else set(COLUMNS)
    assert metadata["owner"]=="postgres"
    owner=metadata["owner"]
    metadata_stage="metadata_tables"
    rows=metadata["tables"]; assert len(rows)==len(tables)
    assert {r["table"] for r in rows}==tables
    assert all(r["owner"]==owner and r["rls"] is True and r["force"] is False and r["kind"]=="r" for r in rows)
    metadata_stage="metadata_columns"
    actual={}
    for r in metadata["columns"]:
        key=(r["table"],r["column"]); assert key not in actual
        actual[key]=(r["type"],r["notnull"],r["default"])
    expected={(t,k):v for t in tables for k,v in (PROFILE if first else COLUMNS[t]).items()}
    # pg_get_expr() can omit schema qualification for visible built-ins; do not
    # allow arbitrary functions or change actual defaults.
    assert actual==expected
    def check_policies(rows,expected):
        actual={}
        for r in rows:
            key=(r["table"],r["name"]); assert key not in actual and r["permissive"] is True and r["roles"]==[0] and type(r["roles"][0]) is int
            actual[key]=(r["cmd"],norm(r["using"]),norm(r["check"]))
        assert actual=={(t,n):v for t,p in expected.items() for n,v in p.items()}
    metadata_stage="metadata_public_policies"
    check_policies(metadata["policies"], {t:POLICIES[t] for t in tables})
    metadata_stage="metadata_storage_policies"
    check_policies(metadata["storage_policies"], {} if first else {"objects":STORAGE_POLICIES})
    metadata_stage="metadata_constraints"
    expected=set()
    for t in tables:
        expected.add((t,"p",("id",),None,None,(),None))
        if t in UNIQUES: expected.add((t,"u",UNIQUES[t],None,None,(),None))
        for col,(sch,target) in FKS[t].items(): expected.add((t,"f",(col,),sch,target,("id",),"c"))
    actual=[(r["table"],r["kind"],tuple(r["keys"]),r["target_schema"],r["target_table"],tuple(r["target_keys"]),r["delete"]) for r in metadata["constraints"]]
    assert len(actual)==len(expected) and set(actual)==expected
    assert all(r["valid"] is True and r["deferred"] is False for r in metadata["constraints"])
    metadata_stage="metadata_indexes"
    indexes=metadata["indexes"]; assert len(indexes)==(2 if first else 20)
    assert all(r["valid"] is True and r["ready"] is True and r["method"]=="btree" and r["simple"] is True for r in indexes)
    assert {r["name"]:(r["table"],r["column"]) for r in indexes if not r["unique"]}==({} if first else APP_INDEXES)
    assert all(r["column_count"]==1 for r in indexes if not r["unique"])
    metadata_stage="metadata_functions"
    funcs=metadata["functions"]; expected_funcs=set(list(FUNCS)[:2]) if first else set(FUNCS)
    assert len(funcs)==len(expected_funcs) and {r["name"] for r in funcs}==expected_funcs
    for r in funcs:
        lang,ret,n,sec,vol=FUNCS[r["name"]]
        assert (r["language"],r["returns"],r["nargs"],r["security"],r["volatility"])==(lang,ret,n,sec,vol)
        source_text="\n".join((Path.cwd()/FILES[i][0]).read_text() for i in (0,2))
        matched=re.search(r"CREATE OR REPLACE FUNCTION public\."+re.escape(r["name"])+r"\([^)]*\).*?AS \$\$(.*?)\$\$",source_text,re.S)
        assert matched and r["body"]==matched.group(1)
        assert r["owner"]==owner and r["settings"]==["search_path=public"] and r["args"]==("uuid" if n else "")
    metadata_stage="metadata_triggers"
    triggers=metadata["triggers"]; expected_triggers=set(list(TRIGGERS)[:2]) if first else set(TRIGGERS)
    assert len(triggers)==len(expected_triggers) and {r["name"] for r in triggers}==expected_triggers
    for r in triggers:
        assert (r["schema"],r["table"],r["type"],r["function"])==TRIGGERS[r["name"]] and r["enabled"]=="O" and r["ordinary"] is True and r["function_schema"]=="public"
    metadata_stage="metadata_buckets"
    assert metadata["buckets"]==([] if first else [{"id":"avatars","name":"avatars","public":True},{"id":"item-images","name":"item-images","public":True}])
    metadata_stage="metadata_publication"
    assert metadata["publication"]==([] if first else ["public.matches","public.messages"])

if __name__ == '__main__':
    if sys.argv[1:]==['sources']:
        verify_sources(Path.cwd())
    elif len(sys.argv)==3 and sys.argv[1]=='metadata' and sys.argv[2] in ('1','3'):
        # Bound expected metadata transfer; no unexpected catalog content logged.
        try:
            payload=sys.stdin.read(131073); assert len(payload)<=131072
            verify_metadata(json.loads(payload),int(sys.argv[2]))
        except Exception:
            print(metadata_stage)
            raise SystemExit(1)
    else:
        raise SystemExit(1)
