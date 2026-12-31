"""Held J77 typed stage verifier. Source-only: no SQL engine, no activation.
This module is not a catalog parser and cannot promote a receipt. Its input must
come from the separately reviewed stage-aware exact PG17 metadata/identity/ACL
adapter; in particular the view and policy tuples require independent exact
source/deparse grammar. No model-derived values may be used as that adapter's
observations. Untouched merges retain the complete predecessor's raw catalog
and physical projection. Global defaults must be independently verified from
actual188/pinned stock before passing this layer.
"""
import hashlib,json,re
from dataclasses import dataclass,replace
from types import MappingProxyType
PIN=json.loads("{\"base\":{\"public.is_user_suspended\":{\"name\":\"public.is_user_suspended\",\"signature\":\"uuid\",\"argnames\":[\"_user_id\"],\"result\":\"boolean\",\"defaults\":[],\"out\":[],\"language\":\"sql\",\"volatile\":\"s\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":127,\"bodySHA256\":\"5fd2c23b7aedf9ffd76155ab150897f6cf755267024fe490bf2ac0fcaeb4a0d0\"},\"public.has_role\":{\"name\":\"public.has_role\",\"signature\":\"uuid,public.app_role\",\"argnames\":[\"_user_id\",\"_role\"],\"result\":\"boolean\",\"defaults\":[],\"out\":[],\"language\":\"sql\",\"volatile\":\"s\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":281,\"bodySHA256\":\"f4f0710443a3b3d33b629efb37ac943b729625459fd727e2ffccb754f5da9a9b\"},\"public.is_staff\":{\"name\":\"public.is_staff\",\"signature\":\"uuid\",\"argnames\":[\"_user_id\"],\"result\":\"boolean\",\"defaults\":[],\"out\":[],\"language\":\"sql\",\"volatile\":\"s\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":128,\"bodySHA256\":\"58a48d4e6d352c5ecf64c2617b080f9052cd7f9afa8832a08d36af6c1dfaf9f7\"},\"public.join_waitlist\":{\"name\":\"public.join_waitlist\",\"signature\":\"text,text\",\"argnames\":[\"p_email\",\"p_referred_by\"],\"result\":\"jsonb\",\"defaults\":[\"NULL::text\"],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":742,\"bodySHA256\":\"8c22dfb08e9b37a63afe3425a6383cad4e6d0495e3dd50309cbbdfb27f11384f\"},\"public.register_beta_tester\":{\"name\":\"public.register_beta_tester\",\"signature\":\"text,text,text,boolean\",\"argnames\":[\"p_name\",\"p_email\",\"p_platform\",\"p_privacy_accepted\"],\"result\":\"void\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":618,\"bodySHA256\":\"11dbdbf30c2f2bec8d6462555e906de056f7cbeb9978c1b05081be4583664e3a\"},\"public.handle_new_user\":{\"name\":\"public.handle_new_user\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":156,\"bodySHA256\":\"7d9a54520c2b31b002468209c47c174bae07c0e977df1d1b0a94a4c3eb7c0bd7\"},\"public.create_quantity_proposal\":{\"name\":\"public.create_quantity_proposal\",\"signature\":\"uuid[],uuid,integer,integer[]\",\"argnames\":[\"p_my_item_ids\",\"p_their_item_id\",\"p_cash_amount_cents\",\"p_quantities\"],\"result\":\"uuid\",\"defaults\":[\"0\",\"NULL::integer[]\"],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":3242,\"bodySHA256\":\"8231211a4e24e752af774dfb90732889ca33be7e89c053dc62869159e2e7428e\"},\"public.invalidate_stale_push\":{\"name\":\"public.invalidate_stale_push\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":404,\"bodySHA256\":\"255e42ee8f1ac290a427370b97489eacce5b093002631f00aea4b10399f471d5\"},\"public.tr_push_new_message\":{\"name\":\"public.tr_push_new_message\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":774,\"bodySHA256\":\"8d50caf991c05954d27ec910a1de1b35ba77bd433f97bcc20da1bdf1401f456b\"},\"public.send_message\":{\"name\":\"public.send_message\",\"signature\":\"uuid,text,text,text\",\"argnames\":[\"p_conversation_id\",\"p_content\",\"p_message_type\",\"p_media_url\"],\"result\":\"public.messages\",\"defaults\":[\"'text'::text\",\"NULL::text\"],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":2122,\"bodySHA256\":\"27a13d993dd30ace43eeb44d0e9dfc53f1cbd061d61a926a589d4e69d7d2206d\"},\"public.validate_profile_fields\":{\"name\":\"public.validate_profile_fields\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":false,\"configuration\":[\"search_path=public\"],\"bodyBytes\":1053,\"bodySHA256\":\"a0981187f87b6a80868d026be85c06a2858dbc2946e46f8f4ba81b16edd1338f\"},\"public.validate_catalogue_fields\":{\"name\":\"public.validate_catalogue_fields\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":false,\"configuration\":[\"search_path=public\"],\"bodyBytes\":1041,\"bodySHA256\":\"423de64ff087ec883c85ddb9803d94c68fda1ecf36f0598f950e04d2b2af7fba\"}},\"stages\":{\"189\":{\"replace\":[\"public.is_user_suspended\",\"public.has_role\",\"public.is_staff\",\"public.join_waitlist\",\"public.register_beta_tester\"],\"add\":[\"private.is_user_suspended\",\"private.has_role\",\"private.is_staff\",\"private.users_blocked\",\"private.limit_signup\"],\"spec\":{\"private.is_user_suspended\":{\"name\":\"private.is_user_suspended\",\"signature\":\"uuid\",\"argnames\":[\"_user_id\"],\"result\":\"boolean\",\"defaults\":[],\"out\":[],\"language\":\"sql\",\"volatile\":\"s\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":127,\"bodySHA256\":\"5fd2c23b7aedf9ffd76155ab150897f6cf755267024fe490bf2ac0fcaeb4a0d0\"},\"public.is_user_suspended\":{\"name\":\"public.is_user_suspended\",\"signature\":\"uuid\",\"argnames\":[\"_user_id\"],\"result\":\"boolean\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"s\",\"definer\":false,\"configuration\":[\"search_path=public\"],\"bodyBytes\":210,\"bodySHA256\":\"8f7d7487be09ec06be58e117d396de18968fe6494b03101f75dc77c8097bd2c6\"},\"private.has_role\":{\"name\":\"private.has_role\",\"signature\":\"uuid,public.app_role\",\"argnames\":[\"_user_id\",\"_role\"],\"result\":\"boolean\",\"defaults\":[],\"out\":[],\"language\":\"sql\",\"volatile\":\"s\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":281,\"bodySHA256\":\"f4f0710443a3b3d33b629efb37ac943b729625459fd727e2ffccb754f5da9a9b\"},\"public.has_role\":{\"name\":\"public.has_role\",\"signature\":\"uuid,public.app_role\",\"argnames\":[\"_user_id\",\"_role\"],\"result\":\"boolean\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"s\",\"definer\":false,\"configuration\":[\"search_path=public\"],\"bodyBytes\":207,\"bodySHA256\":\"09fa85e5e18a40f42cb36c4dd7c6195cc874793f6aff9e6369600c294907651a\"},\"private.is_staff\":{\"name\":\"private.is_staff\",\"signature\":\"uuid\",\"argnames\":[\"_user_id\"],\"result\":\"boolean\",\"defaults\":[],\"out\":[],\"language\":\"sql\",\"volatile\":\"s\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":130,\"bodySHA256\":\"2281e031a7fcea3589894ad08664213f6d4e34f386f17e11c9dade7578210c6f\"},\"public.is_staff\":{\"name\":\"public.is_staff\",\"signature\":\"uuid\",\"argnames\":[\"_user_id\"],\"result\":\"boolean\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"s\",\"definer\":false,\"configuration\":[\"search_path=public\"],\"bodyBytes\":201,\"bodySHA256\":\"4cb0b3b5d613e83c644317f188a6198c596593ca3a3892bceb00c67ffa6482d0\"},\"private.users_blocked\":{\"name\":\"private.users_blocked\",\"signature\":\"uuid,uuid\",\"argnames\":[\"a\",\"b\"],\"result\":\"boolean\",\"defaults\":[],\"out\":[],\"language\":\"sql\",\"volatile\":\"s\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":126,\"bodySHA256\":\"26cb16e939552eba0859867da59124dac8ed78faa17e1b2921bfd9fb077f16f9\"},\"private.limit_signup\":{\"name\":\"private.limit_signup\",\"signature\":\"\",\"argnames\":[],\"result\":\"void\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":643,\"bodySHA256\":\"931f6f799699f323c1d0a1a0e595764732a14a94b8ebaf706099df5ac3ed50c3\"},\"public.join_waitlist\":{\"name\":\"public.join_waitlist\",\"signature\":\"text,text\",\"argnames\":[\"p_email\",\"p_referred_by\"],\"result\":\"jsonb\",\"defaults\":[\"NULL::text\"],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":776,\"bodySHA256\":\"f975562e419a1fdc25c607d84c3e469e82534db71a87efff9479514eac338ea0\"},\"public.register_beta_tester\":{\"name\":\"public.register_beta_tester\",\"signature\":\"text,text,text,boolean\",\"argnames\":[\"p_name\",\"p_email\",\"p_platform\",\"p_privacy_accepted\"],\"result\":\"void\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":652,\"bodySHA256\":\"43ac6a935b668d887f74db8179a5d4660cecb36a1cca591b9d7564e0a26c41dd\"}}},\"190\":{\"replace\":[\"public.handle_new_user\"],\"add\":[],\"spec\":{\"public.handle_new_user\":{\"name\":\"public.handle_new_user\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":236,\"bodySHA256\":\"c3023c40ddc11c38971e7f84373741785a5b21fb20e6523c160df3ba8ac404a6\"}}},\"191\":{\"replace\":[\"public.create_quantity_proposal\",\"public.invalidate_stale_push\",\"public.tr_push_new_message\"],\"add\":[],\"spec\":{\"public.create_quantity_proposal\":{\"name\":\"public.create_quantity_proposal\",\"signature\":\"uuid[],uuid,integer,integer[]\",\"argnames\":[\"p_my_item_ids\",\"p_their_item_id\",\"p_cash_amount_cents\",\"p_quantities\"],\"result\":\"uuid\",\"defaults\":[\"0\",\"NULL::integer[]\"],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":3761,\"bodySHA256\":\"08aed5c30998adfd6b27e978193ffe705fb80039b0efa3599f26dc484b977958\"},\"public.invalidate_stale_push\":{\"name\":\"public.invalidate_stale_push\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":393,\"bodySHA256\":\"dc33e9067b082744e1b93a406c616b60825da475c8e58759b2ad0c50966fbdda\"},\"public.tr_push_new_message\":{\"name\":\"public.tr_push_new_message\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":794,\"bodySHA256\":\"808a9a57ced908e43270ab3a5a087446b088813f4ab9a2f5e2d2f823dce1039c\"}}},\"192\":{\"replace\":[],\"add\":[\"public.guard_reserved_item_media\"],\"spec\":{\"public.guard_reserved_item_media\":{\"name\":\"public.guard_reserved_item_media\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":539,\"bodySHA256\":\"ed557d67fa175c194f96534be0f7801768746151d0ec74df2b7ff59c2b52e973\"}}},\"193\":{\"replace\":[\"public.validate_profile_fields\"],\"add\":[],\"spec\":{\"public.validate_profile_fields\":{\"name\":\"public.validate_profile_fields\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":1053,\"bodySHA256\":\"a0981187f87b6a80868d026be85c06a2858dbc2946e46f8f4ba81b16edd1338f\"}}},\"194\":{\"replace\":[\"public.send_message\",\"public.validate_profile_fields\",\"public.validate_catalogue_fields\",\"public.handle_new_user\"],\"add\":[],\"spec\":{\"public.send_message\":{\"name\":\"public.send_message\",\"signature\":\"uuid,text,text,text\",\"argnames\":[\"p_conversation_id\",\"p_content\",\"p_message_type\",\"p_media_url\"],\"result\":\"public.messages\",\"defaults\":[\"'text'::text\",\"NULL::text\"],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":2203,\"bodySHA256\":\"9c379f7a49ff71042a6ef1d9dff183ed45b19cb72ae3599b8683121b49905272\"},\"public.validate_profile_fields\":{\"name\":\"public.validate_profile_fields\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":1167,\"bodySHA256\":\"f8ce39fb1f378556d5843dfb0f97701577cf2d83fb9af9f617e7cd5677b6baa3\"},\"public.validate_catalogue_fields\":{\"name\":\"public.validate_catalogue_fields\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":false,\"configuration\":[\"search_path=public\"],\"bodyBytes\":1311,\"bodySHA256\":\"143d9c5c455855c992189059895621ac31a26a70c1824d03792bd7c17ea85cf9\"},\"public.handle_new_user\":{\"name\":\"public.handle_new_user\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":506,\"bodySHA256\":\"112ca85427ff0cb5da5b528d8a701438de68f13ecc4a4f4980f4d14a214fc30a\"}}},\"195\":{\"replace\":[\"public.validate_profile_fields\"],\"add\":[],\"spec\":{\"public.validate_profile_fields\":{\"name\":\"public.validate_profile_fields\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":1344,\"bodySHA256\":\"44778df72813c1a0250d96e6de04f0b301f3c5114591cf4d5c0d8cc81316b137\"}}},\"196\":{\"replace\":[\"public.validate_catalogue_fields\"],\"add\":[],\"spec\":{\"public.validate_catalogue_fields\":{\"name\":\"public.validate_catalogue_fields\",\"signature\":\"\",\"argnames\":[],\"result\":\"trigger\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":false,\"configuration\":[\"search_path=public\"],\"bodyBytes\":1523,\"bodySHA256\":\"876c0d53f0276137625ca418a57b8222cbfd2e1bf3298925329bc1647e0b5e37\"}}},\"197\":{\"replace\":[\"private.limit_signup\"],\"add\":[],\"spec\":{\"private.limit_signup\":{\"name\":\"private.limit_signup\",\"signature\":\"\",\"argnames\":[],\"result\":\"void\",\"defaults\":[],\"out\":[],\"language\":\"plpgsql\",\"volatile\":\"v\",\"definer\":true,\"configuration\":[\"search_path=public\"],\"bodyBytes\":755,\"bodySHA256\":\"3be31817e413b889a250a36ff2b6d53085368136a3db72a5be2e347c5024764d\"}}},\"198\":{\"replace\":[],\"add\":[\"public.get_profile_completed_trades\"],\"spec\":{\"public.get_profile_completed_trades\":{\"name\":\"public.get_profile_completed_trades\",\"signature\":\"uuid\",\"argnames\":[\"p_user_id\"],\"result\":\"bigint\",\"defaults\":[],\"out\":[],\"language\":\"sql\",\"volatile\":\"s\",\"definer\":true,\"configuration\":[\"search_path=\\\"\\\"\"],\"bodyBytes\":299,\"bodySHA256\":\"c272c1d06fc2d2b7b8674844bc673e8a4eba5505cd9c799bbb95093658de1bce\"}}},\"199\":{\"replace\":[],\"add\":[\"public.get_my_blocked_users\"],\"spec\":{\"public.get_my_blocked_users\":{\"name\":\"public.get_my_blocked_users\",\"signature\":\"\",\"argnames\":[],\"result\":\"record\",\"defaults\":[],\"out\":[[\"user_id\",\"uuid\"],[\"display_name\",\"text\"],[\"avatar_url\",\"text\"],[\"blocked_at\",\"timestamptz\"]],\"language\":\"sql\",\"volatile\":\"s\",\"definer\":true,\"configuration\":[\"search_path=\\\"\\\"\"],\"bodyBytes\":493,\"bodySHA256\":\"4953ccb408f6aaa41544c17f7a5cc8c410a18d870cadc27dfb8da5f28e87d488\"}}}},\"source\":[[189,\"supabase/migrations/20261022210000_qa_privacy_and_signup_limits.sql\",6871,\"2757bcdb360a18b117de76e0e53c919b5d93331c5041f7800136fce6035e648a\",\"a2aaaebc9220b7f5fdb1423accef65bdc2bb37a2\",6857,\"c13e077d3082fd8530b5aa29ebd6c01b929adf109d31a54a73666234591cc47f\"],[190,\"supabase/migrations/20261022220000_profile_signup_default.sql\",431,\"46b68650f814a38e9563f9bd7f49c098d69b428bb29a8a69e93c19d7a638947b\",\"b92ffc722b56f5eedeec2e758dadea20daa3076c\",431,\"46b68650f814a38e9563f9bd7f49c098d69b428bb29a8a69e93c19d7a638947b\"],[191,\"supabase/migrations/20261022230000_proposal_retry_and_push_revalidation.sql\",5585,\"cb1d7d5ba48fbe085f699d7aa87d9ce8ce4a4aa03b8b704e5c9eeafca96e7684\",\"a8756e667b447c61b31cd18aeb47d5ae283282b0\",5570,\"83ca5d4a5f541164b95d6765102a3abd5a8fdcb742ba5a66a44cf41bedf97a05\"],[192,\"supabase/migrations/20261022233000_accepted_trade_media_guard.sql\",1080,\"7d773ac97855d8934c56aa7c8737805c0827b75feacdf187df58a5b90c7ad3b9\",\"2895f0cdc17f0629027014590a5fdc75923d4309\",1080,\"7d773ac97855d8934c56aa7c8737805c0827b75feacdf187df58a5b90c7ad3b9\"],[193,\"supabase/migrations/20261022234000_profile_validator_permissions.sql\",153,\"19a243846372ab7c5d159f1c6135e18dfdd8d3464f77eb56ef7808e71cc83645\",\"67a4f5973c785d2ef2caa68aed6356580a6beb95\",153,\"19a243846372ab7c5d159f1c6135e18dfdd8d3464f77eb56ef7808e71cc83645\"],[194,\"supabase/migrations/20261022235000_unicode_whitespace_validation.sql\",5957,\"3263cafa35a0327c957ab8397c3ac23ac19d958f1551671e3bf65d98ece227b1\",\"ccb10cea2dd4d20d5a9bdcef70cba0384f79a29d\",5943,\"a77b9581de08511fd26883c23323640e8367c9db3d4ac14834aa963240615145\"],[195,\"supabase/migrations/20261022235500_preserve_legacy_profile_updates.sql\",1605,\"59ce0fe1611de838a3ce38a46be64d83d9b3a39f9a0b9fdc40033bf08c88422e\",\"1a66ff7b16060847c080fe4343e776dedc7e0e97\",1605,\"59ce0fe1611de838a3ce38a46be64d83d9b3a39f9a0b9fdc40033bf08c88422e\"],[196,\"supabase/migrations/20261022235900_item_price_and_condition_bounds.sql\",1756,\"c7cd1a361072a17f0ec76e25b4ea522d162e1b57f96c620c906c04f38f8024d8\",\"00c869c6643acba69ec11e5428eba27703fd67cd\",1756,\"c7cd1a361072a17f0ec76e25b4ea522d162e1b57f96c620c906c04f38f8024d8\"],[197,\"supabase/migrations/20261023000000_bound_public_signup_quota.sql\",967,\"3db566b7f4a8d832671f9f577b732b7f004f88e059acd58cc633cc0bcc46b09f\",\"14553bea63bf6f35836e417d7cfee2138dbc8c17\",967,\"3db566b7f4a8d832671f9f577b732b7f004f88e059acd58cc633cc0bcc46b09f\"],[198,\"supabase/migrations/20261023100000_public_profile_completed_trades.sql\",698,\"def3bd5903ffc249f7c68ac1da54676b74cfad50d4a8752adaff34381b191dd9\",\"dcbf913751861e3fd251bde0cfbae2b86026a292\",698,\"def3bd5903ffc249f7c68ac1da54676b74cfad50d4a8752adaff34381b191dd9\"],[199,\"supabase/migrations/20261023103000_blocked_profile_directory_access.sql\",1086,\"915dc5e9bd40efcf8f4fb6f21769e4563572464255452d93ca446e10145b9ce1\",\"ad1771e39476967b541ce35d7345108a3ade8a81\",1086,\"915dc5e9bd40efcf8f4fb6f21769e4563572464255452d93ca446e10145b9ce1\"]]}")
BODY=PIN["base"];STAGES={int(k):v for k,v in PIN["stages"].items()}
ORDINALS=tuple(range(189,200))
def ck(ok):
    if ok is not True:raise ValueError("held J77 mismatch")
def oid(v):return type(v)is int and 1<=v<=4294967295
def sha(v):return type(v)is str and re.fullmatch("[0-9a-f]{64}",v)is not None
def exactstrings(xs):return type(xs)is tuple and all(type(v)is str and 0<len(v)<=512 for v in xs)
def kv(x):return tuple(tuple(v) if type(v)is list else v for v in x)
def sha_bytes(b):return hashlib.sha256(b).hexdigest()
def check_source(ordinal,original,retained):
    ck(type(ordinal)is int and ordinal in ORDINALS and type(original)is bytes and type(retained)is bytes)
    i,p,n,h,g,dn,dh=PIN["source"][ordinal-189]
    ck(i==ordinal and len(original)==n and sha_bytes(original)==h and len(retained)==dn and sha_bytes(retained)==dh)
    ck(hashlib.sha1(("blob "+str(n)).encode()+b"\x00"+original).hexdigest()==g)
    return True
# Names are canonical resolved schema-qualified types, never aliases inferred from arbitrary text.
@dataclass(frozen=True)
class Routine:
    oid:int
    name:str
    signature:str
    argnames:tuple
    result:str
    defaults:tuple
    out:tuple
    language:str
    volatile:str
    definer:bool
    configuration:tuple
    body_bytes:int
    body_sha:str
    owner:str
    kind:str
    returns_set:bool
    strict:bool
    leakproof:bool
    parallel:str
    cost:int
    rows:int
    other_digest:str
    acl:tuple
def acl_ok(a,kind):
    allowed={"f":("EXECUTE",),"t":("DELETE","INSERT","MAINTAIN","REFERENCES","SELECT","TRIGGER","TRUNCATE","UPDATE"),"n":("CREATE","USAGE")}[kind]
    ck(type(a)is tuple and all(type(r)is tuple and len(r)==4 and type(r[0])is str and r[1]=="postgres" and r[2]in allowed and type(r[3])is bool for r in a))
    ck(a==tuple(sorted(set(a))) and len(a)==len(set((r[0],r[1],r[2])for r in a)))
    return True
def grants(roles,rights):
    return tuple(sorted((r,"postgres",v,False) for r in roles for v in rights))
def revoke(a,roles):return tuple(row for row in a if row[0]not in roles)
def grant(a,b):
    ck(not(set((r[0],r[1],r[2])for r in a if r[3])&set((r[0],r[1],r[2])for r in b)))
    return tuple(sorted(set(a)|set(b)))
FALL=grants(("PUBLIC","anon","authenticated","postgres","service_role"),("EXECUTE",))
USER=revoke(FALL,("PUBLIC",))
AUTH=revoke(FALL,("PUBLIC","anon"))
BASE_ACL={
 "public.is_user_suspended":AUTH,"public.has_role":AUTH,"public.is_staff":AUTH,
 "public.join_waitlist":USER,"public.register_beta_tester":USER,
 "public.create_quantity_proposal":AUTH,"public.send_message":AUTH,
 "public.validate_catalogue_fields":USER,"public.validate_profile_fields":USER,
 "public.invalidate_stale_push":USER,"public.handle_new_user":FALL,"public.tr_push_new_message":FALL
}
def prior_acl(n,stage):
    a=BASE_ACL[n]
    return revoke(a,("PUBLIC",))if stage>=190 and n=="public.handle_new_user"else a
ALL=("DELETE","INSERT","MAINTAIN","REFERENCES","SELECT","TRIGGER","TRUNCATE","UPDATE")
VIEW_ACL=grant(grants(("postgres","service_role"),ALL),grants(("anon","authenticated"),("SELECT",)))
@dataclass(frozen=True)
class Defaults:
    # Caller must bind these exact canonical rows to externally verified
    # immutable predecessor and pinned stock before use; the model does not
    # self-certify them. Hash computed over full typed grant arrays.
    private_function:tuple
    private_table:tuple
    pin:str
def default_digest(a,b):
    return sha_bytes(json.dumps([a,b],separators=(",",":"),ensure_ascii=True).encode())
def check_defaults(d,pinned):
    ck(isinstance(d,Defaults) and sha(pinned) and d.pin==pinned)
    ck(acl_ok(d.private_function,"f") and acl_ok(d.private_table,"t") and d.pin==default_digest(d.private_function,d.private_table))
    ck(("postgres","postgres","EXECUTE",False)in d.private_function and all(("postgres","postgres",r,False)in d.private_table for r in ALL))
def spec_tuple(n,s):
    return (n,s["signature"],tuple(s["argnames"]),s["result"],tuple(s["defaults"]),tuple(tuple(x)for x in s["out"]),s["language"],s["volatile"],s["definer"],tuple(s["configuration"]),s["bodyBytes"],s["bodySHA256"])
def actual_tuple(v):
    return (v.name,v.signature,v.argnames,v.result,v.defaults,v.out,v.language,v.volatile,v.definer,v.configuration,v.body_bytes,v.body_sha)
def routine(v):
    ck(type(v)is Routine and oid(v.oid) and type(v.name)is str and v.name in TARGETS and type(v.signature)is str and type(v.argnames)is tuple and all(type(i)is str for i in v.argnames))
    ck(type(v.result)is str and type(v.defaults)is tuple and type(v.out)is tuple and all(type(x)is tuple and len(x)==2 and all(type(y)is str for y in x)for x in v.out))
    ck(v.language in ("plpgsql","sql") and v.volatile in ("s","v") and type(v.definer)is bool and exactstrings(v.configuration))
    ck(type(v.body_bytes)is int and 0<v.body_bytes<=65536 and sha(v.body_sha)and v.owner=="postgres"and v.kind=="f")
    ck(type(v.returns_set)is bool and v.returns_set==bool(v.out)and v.strict is False and v.leakproof is False and v.parallel=="u")
    ck(type(v.cost)is int and v.cost==100 and type(v.rows)is int and v.rows==(1000 if v.returns_set else 0)and sha(v.other_digest)and acl_ok(v.acl,"f"))
    return v
TARGETS=frozenset(BODY)|frozenset(k for v in STAGES.values()for k in v["spec"])
def expected(stage):
    ck(type(stage)is int and 188<=stage<=199)
    b=dict(BODY)
    for i in range(189,stage+1):b.update(STAGES[i]["spec"])
    return b
def new_acl(n,d):
    if n.startswith("private."):
        if n=="private.limit_signup":return revoke(d.private_function,("PUBLIC","anon","authenticated"))
        return grant(revoke(d.private_function,("PUBLIC",)),grants(("anon","authenticated","service_role"),("EXECUTE",)))
    if n=="public.guard_reserved_item_media":return revoke(FALL,("PUBLIC",))
    ck(n in ("public.get_profile_completed_trades","public.get_my_blocked_users"))
    return grant(revoke(FALL,("PUBLIC","anon")),grants(("authenticated",),("EXECUTE",)))
@dataclass(frozen=True)
class PrivateScope:
    schema:int
    schema_acl:tuple
    table:int
    table_acl:tuple
    index_oid:int
    constraint_oid:int
    # exact source-derived column rows (name,type,notnull,default-token)
    columns:tuple
    rows:int
    rls:bool
    force_rls:bool
    # no additional objects, constraints, triggers, indexes, default-ACLs,
    # policies, ACL rows or CREATE grants in this scope
    unexpected:tuple
@dataclass(frozen=True)
class View:
    oid:int
    rule_oid:int
    directory_oid:int
    columns:tuple
    options:tuple|None
    semantic:tuple
    rewrite_digest:str
    view_acl:tuple
    directory_acl:tuple
    directory_cols_acl:tuple
    # separately derived all-table/column and reachable SET ROLE denial
    directory_clients_denied:bool
@dataclass(frozen=True)
class ItemPolicy:
    oid:int
    relation_oid:int
    role_oids:tuple
    cmd:str
    permissive:bool
    expression:tuple
    check:object
@dataclass(frozen=True)
class MediaGuard:
    oid:int
    table_oid:int
    table:str
    function_oid:int
    kind:int
    enabled:str
    attributes:tuple
    when:object
    internal:bool
    deferrable:bool
    initial_deferred:bool
    arguments:tuple
    transitions:tuple
@dataclass(frozen=True)
class Frame:
    stage:int
    routines:tuple # sorted (qualified-name, Routine)
    private:PrivateScope|None
    view:View
    items:ItemPolicy
    media_guards:tuple
    fixed_other:tuple # complete keyed logical+physical receipt projection
    sterile:bool
    workers_off:bool
    provider_actions:bool
    privacy_traffic:bool
    package_digest:str
COLS=("id","user_id","display_name","avatar_url","bio","location","created_at","updated_at","onboarding_completed")
BEFORE_VIEW=("profile_directory",COLS,"direct-columns","no-filter")
AFTER_VIEW=("profile_directory",COLS,("CASE-LIKE-THEN-ELSE","avatar_url",("scalar-runtime_settings","value","name","storage_public_origin","rtrim-/"),"/storage/v1/object/public/avatars/","%","NULL"),("NOT","private.users_blocked","auth.uid()","profile_directory.user_id"))
# Typed semantic tuples are not SQL or AST parsers; external exact deparse/typed
# RTE adapter must independently prove every field including casts/order/cardinality.
BEFORE_POLICY=("OR",("EQ","status","active"),("EQ",("scalar-select","auth.uid()"),"user_id"))
AFTER_POLICY=("OR",("EQ","user_id","auth.uid()"),("AND",("EQ","status","active"),("NOT","private.users_blocked","auth.uid()","user_id")))
COL_PRIVATE=(("source","text",True,None),("window_start","timestamptz",True,"now()"),("attempts","integer",True,"0"))
def acl_column_rows(rows,colnames):
    ck(type(rows)is tuple and len(rows)==len(colnames) and tuple(r[0] for r in rows)==colnames and all(type(r)is tuple and len(r)==2 and acl_ok(r[1],"t")for r in rows))
    # pg_attribute column ACL may only reference INSERT/SELECT/UPDATE/REFERENCES.
    ck(all(v[2]in ("INSERT","SELECT","UPDATE","REFERENCES")for _,a in rows for v in a))
def private_scope(p,d):
    ck(type(p)is PrivateScope and all(oid(v)for v in(p.schema,p.table,p.index_oid,p.constraint_oid)) and p.table!=p.index_oid)
    ck(p.schema_acl==grant(grants(("postgres",),("CREATE","USAGE")),grants(("authenticated","anon","service_role"),("USAGE",))))
    ck(p.table_acl==revoke(d.private_table,("PUBLIC","anon","authenticated")) and p.columns==COL_PRIVATE and all(type(p.columns[i][2])is bool for i in range(3)))
    ck(type(p.rows)is int and p.rows==0 and p.rls is False and p.force_rls is False and p.unexpected==())
def verify(v,d,pinned):
    check_defaults(d,pinned)
    ck(type(v)is Frame and v.sterile is True and v.workers_off is True and v.provider_actions is False and v.privacy_traffic is False and sha(v.package_digest))
    spec=expected(v.stage);ck(type(v.routines)is tuple and len(v.routines)==len(spec) and all(type(x)is tuple and len(x)==2 for x in v.routines))
    ck(tuple(n for n,_ in v.routines)==tuple(sorted(spec)))
    rows=dict(v.routines);ck(len(set(x.oid for x in rows.values()))==len(rows))
    for n,r in rows.items():
        routine(r);ck(actual_tuple(r)==spec_tuple(n,spec[n]))
        if n not in BODY:ck(r.acl==new_acl(n,d))
        else:ck(r.acl==prior_acl(n,v.stage))
    ck((v.private is None)is(v.stage==188))
    if v.private is not None:private_scope(v.private,d)
    w=v.view;ck(type(w)is View and all(oid(i)for i in(w.oid,w.rule_oid,w.directory_oid)) and w.oid!=w.directory_oid and w.columns==COLS and sha(w.rewrite_digest))
    opts=("security_barrier=true","security_invoker=true")if v.stage==188 else (("security_barrier=true","security_invoker=false")if v.stage==199 else None)
    ck(w.options==opts and w.semantic==(BEFORE_VIEW if v.stage==188 else AFTER_VIEW)and w.view_acl==VIEW_ACL)
    ck(acl_ok(w.directory_acl,"t"));acl_column_rows(w.directory_cols_acl,COLS)
    if v.stage<199:ck(w.directory_acl==VIEW_ACL and w.directory_clients_denied is False)
    else:
        ck(w.directory_clients_denied is True and w.directory_acl==revoke(VIEW_ACL,("anon","authenticated","PUBLIC"))and all(not any(a[0]in("anon","authenticated","PUBLIC")for a in aa)for _,aa in w.directory_cols_acl))
    q=v.items;ck(type(q)is ItemPolicy and oid(q.oid)and oid(q.relation_oid)and q.role_oids==(0,)and type(q.role_oids[0])is int and q.cmd=="r"and q.permissive is True and q.check is None and q.expression==(BEFORE_POLICY if v.stage==188 else AFTER_POLICY))
    if v.stage<192:ck(v.media_guards==())
    else:
        ck(type(v.media_guards)is tuple and len(v.media_guards)==2 and all(type(g)is MediaGuard for g in v.media_guards))
        ck(tuple(g.table for g in v.media_guards)==("public.item_images","public.item_videos"))
        ck(len({g.oid for g in v.media_guards})==2 and len({g.table_oid for g in v.media_guards})==2)
        for g in v.media_guards:
            ck(all(oid(x)for x in (g.oid,g.table_oid,g.function_oid))and g.function_oid==rows["public.guard_reserved_item_media"].oid)
            ck(type(g.kind)is int and g.kind==31 and g.enabled=="O"and g.attributes==()and g.when is None and g.internal is False and g.deferrable is False and g.initial_deferred is False and g.arguments==()and g.transitions==())
    ck(type(v.fixed_other)is tuple and len(v.fixed_other)>0 and all(type(x)is tuple and len(x)==2 and type(x[0])is str and sha(x[1])for x in v.fixed_other)and len({x[0]for x in v.fixed_other})==len(v.fixed_other)and v.fixed_other==tuple(sorted(v.fixed_other)))
    return True
def transition(i,b,a,d,pinned):
    ck(type(i)is int and i in ORDINALS and b.stage==i-1 and a.stage==i and verify(b,d,pinned)and verify(a,d,pinned))
    ck(b.fixed_other==a.fixed_other and b.package_digest==a.package_digest)
    br=dict(b.routines);ar=dict(a.routines);delta=STAGES[i];add=set(delta["add"]);changed=set(delta["replace"])
    ck(set(ar)-set(br)==add and not(set(br)-set(ar)))
    for n in sorted(br):
        early=br[n];late=ar[n]
        if n not in changed:ck(early==late);continue
        # Only explicitly source-defined fields can differ. No changed
        # physical identity or unmodeled raw pg_proc columns.
        s=delta["spec"][n];want=replace(early,language=s["language"],volatile=s["volatile"],definer=s["definer"],configuration=tuple(s["configuration"]),body_bytes=s["bodyBytes"],body_sha=s["bodySHA256"])
        if i==190 and n=="public.handle_new_user":want=replace(want,acl=revoke(early.acl,("PUBLIC",)))
        ck(want==late)
    ck(not ({ar[n].oid for n in add}&{v.oid for v in br.values()}))
    if i==189:
        ck(b.private is None and a.private is not None)
        ck(a.items.oid!=b.items.oid and a.items.relation_oid==b.items.relation_oid and a.view.rewrite_digest!=b.view.rewrite_digest)
        ck(a.view==replace(b.view,options=None,semantic=AFTER_VIEW,rewrite_digest=a.view.rewrite_digest))
        ck(a.media_guards==b.media_guards)
    else:
        ck(a.private==b.private and a.items==b.items)
        if i==199:
            ck(a.view==replace(b.view,options=("security_barrier=true","security_invoker=false"),directory_acl=revoke(b.view.directory_acl,("anon","authenticated","PUBLIC")),directory_cols_acl=tuple((n,revoke(acl,("anon","authenticated","PUBLIC"))) for n,acl in b.view.directory_cols_acl),directory_clients_denied=True))
        else:ck(a.view==b.view)
        if i==192:ck(b.media_guards==()and len(a.media_guards)==2)
        else:ck(a.media_guards==b.media_guards)
    return True
def fresh(i,b,a,fresh,d,pinned):
    ck(transition(i,b,a,d,pinned) and verify(fresh,d,pinned) and fresh.stage==i and fresh==a)
    return True
def run(*args,**kwargs):raise ValueError("HELD J77; actual188 and peer-reviewed complete runtime required")
