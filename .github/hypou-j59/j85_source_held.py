"""Held exact #224–226 source admission only. #224 historical top-level
background_jobs backfill omitted, all three exact wrapper-only/omitted
derivatives. Never call functions or worker/provider/client. Await actual223
and full typed catalog closure in a separate sterile transaction.
"""
import hashlib,os,stat,json
from pathlib import Path
PINS=json.loads("[[224,\"supabase/migrations/20261116110900_include_legacy_avatar_extensions_in_cleanup.sql\",[1822,\"062e3af4a73c4ee447e3921c28ee986709561ea7109c9a4f176443f24979baee\",\"31aea72f079ab255edfa714983bd89966443d624\"],[1063,\"d4d5070b4414be641ef9e00df79dd683721c73d045f93fdf3e4dc9d4bd517d5a\",\"c39b3f07d01e005c081366aee5376975d918fb0c\"],[[92,\"b9d0aefb671e36be934cb5f6229ebe4f300a2c8aa52e255f31661484d20c29f1\"],[444,\"9282c70d52031fefe582e04a8307ac5f7cd01c63a790d552fdeb08fe3680301a\"]],{\"lines\":[34,53],\"bytes\":744,\"sha256\":\"09d4b0a15eeedf79a50f6df2cbec9381d78e4fe3dbee533e97e30351fbaa5031\"},54],[225,\"supabase/migrations/20261116123000_chat_audio_send_idempotency.sql\",[3341,\"5b7faf8ebc9ce2e8769fbb2db95ac263a14862c9d67a24249404fafd6aa6cc68\",\"de49bfb6bea3ed9da03c430394693391da51366f\"],[3326,\"e3181a10c406e83479c6b5d4742ebd5ab7d5746c08ecff38c8085dcf88467dcd\",\"ac630178aa719d3bf8d60a31c770ff8904d40b36\"],[[3012,\"03d9347375f181c7d07c3133b9fa24242db908a0a47fef19eb4b77cc0894b726\"]],null,65],[226,\"supabase/migrations/20261116124000_discard_pending_chat_audio.sql\",[1394,\"aa10f4febdd703817ea40262d5d28febe7b7a7e942d3dcb1c1c58b2bbe006f74\",\"991dc08588bea89332053efede40e5e0e4289cb2\"],[1379,\"b9f52d2de11b3aabc2ebbec6ba45076f8470538369855698e97b9300e0ed594f\",\"8ad0b1eefaf3b7d25fd373323f58696955cd7d2a\"],[[994,\"ad65185d0084fdf90fa8006c1f36ccf16677c138d97e52125f9942af79f50d81\"]],null,43]]")
def ck(v):
 if v is not True:raise ValueError("J85 source not admitted")
def pin(i):ck(type(i)is int and 224<=i<=226);return PINS[i-224]
def hashes(v):ck(type(v)is bytes);return [len(v),hashlib.sha256(v).hexdigest(),hashlib.sha1(b"blob "+str(len(v)).encode()+b"\0"+v).hexdigest()]
def admit(i,v):
 q=pin(i);ck(hashes(v)==q[2]and v.startswith(b"BEGIN;\n")and v.endswith(b"COMMIT;\n"))
 l=v.splitlines(keepends=True);ck(len(l)==q[6]and all(x.endswith(b"\n")for x in l))
 if i==224:
  a,b=q[5]["lines"];omit=b"".join(l[a-1:b]);ck(hashes(omit)[:2]==[q[5]["bytes"],q[5]["sha256"]]and omit.startswith(b"INSERT INTO public.background_jobs(kind, dedupe_key, payload, available_at)\nSELECT\n")and omit.endswith(b"ON CONFLICT (dedupe_key) DO NOTHING;\n\n"))
  d=b"".join(l[1:a-1])
 else:ck(q[5]is None);d=v[7:-8]
 ck(hashes(d)==q[3]);tag=b"$function$"if i==225 else b"$$"
 ps=d.split(tag);ck(len(ps)==2*len(q[4])+1 and [hashes(z)[:2]for z in ps[1::2]]==q[4])
 return d
def read_source(root,i):
 q=pin(i);base=Path(root);ck(base.is_absolute()and base.resolve(strict=True)==base)
 f=base/q[1];ck(f.resolve(strict=True)==f);st=f.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==q[2][0])
 fd=os.open(f,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
 with os.fdopen(fd,"rb")as stream:
  cur=os.fstat(stream.fileno());ck(stat.S_ISREG(cur.st_mode)and cur.st_nlink==1 and (st.st_dev,st.st_ino,st.st_size)==(cur.st_dev,cur.st_ino,cur.st_size));v=stream.read(st.st_size+1)
 ck(hashes(v)==q[2]);admit(i,v);return v
def run(*_):raise ValueError("Held until exact actual223 and independent typed closure")
