"""Held pure source admission for the isolated 188-199 candidate, never a SQL runner.
One trusted ordinal and exact immutable source yield only its approved byte slice.
Requires independently verified predecessor + per-ordinal runtime gates supplied by separate code.
No file writes, SQL connections, provider/client calls, or network access.
"""
import hashlib,stat
from pathlib import Path
SOURCE_REF="d0c18bde135f7a9eb674ad1a1eaec3567e40676b"
PINS={
 188:("supabase/migrations/20261022200000_media_cleanup_and_push_eligibility.sql",6204,"3961de64e2e9416132373c23cea6acd0cf4c4f17cabafee810125a5e48cd1b69","9a5fa9f0aa5e8aa1ff6499969666d1679aa7a304","BEGIN;\n".encode("ascii"),"COMMIT;\n".encode("ascii"),6189,"b86d7b7bd0001c3243a86874aa8d7cca87cf8204c45a62364d19b44ea11d82ee"),
 189:("supabase/migrations/20261022210000_qa_privacy_and_signup_limits.sql",6871,"2757bcdb360a18b117de76e0e53c919b5d93331c5041f7800136fce6035e648a","a2aaaebc9220b7f5fdb1423accef65bdc2bb37a2","BEGIN; ".encode("ascii"),"COMMIT;".encode("ascii"),6857,"c13e077d3082fd8530b5aa29ebd6c01b929adf109d31a54a73666234591cc47f"),
 190:("supabase/migrations/20261022220000_profile_signup_default.sql",431,"46b68650f814a38e9563f9bd7f49c098d69b428bb29a8a69e93c19d7a638947b","b92ffc722b56f5eedeec2e758dadea20daa3076c","".encode("ascii"),"".encode("ascii"),431,"46b68650f814a38e9563f9bd7f49c098d69b428bb29a8a69e93c19d7a638947b"),
 191:("supabase/migrations/20261022230000_proposal_retry_and_push_revalidation.sql",5585,"cb1d7d5ba48fbe085f699d7aa87d9ce8ce4a4aa03b8b704e5c9eeafca96e7684","a8756e667b447c61b31cd18aeb47d5ae283282b0","BEGIN;\n".encode("ascii"),"COMMIT;\n".encode("ascii"),5570,"83ca5d4a5f541164b95d6765102a3abd5a8fdcb742ba5a66a44cf41bedf97a05"),
 192:("supabase/migrations/20261022233000_accepted_trade_media_guard.sql",1080,"7d773ac97855d8934c56aa7c8737805c0827b75feacdf187df58a5b90c7ad3b9","2895f0cdc17f0629027014590a5fdc75923d4309","".encode("ascii"),"".encode("ascii"),1080,"7d773ac97855d8934c56aa7c8737805c0827b75feacdf187df58a5b90c7ad3b9"),
 193:("supabase/migrations/20261022234000_profile_validator_permissions.sql",153,"19a243846372ab7c5d159f1c6135e18dfdd8d3464f77eb56ef7808e71cc83645","67a4f5973c785d2ef2caa68aed6356580a6beb95","".encode("ascii"),"".encode("ascii"),153,"19a243846372ab7c5d159f1c6135e18dfdd8d3464f77eb56ef7808e71cc83645"),
 194:("supabase/migrations/20261022235000_unicode_whitespace_validation.sql",5957,"3263cafa35a0327c957ab8397c3ac23ac19d958f1551671e3bf65d98ece227b1","ccb10cea2dd4d20d5a9bdcef70cba0384f79a29d","BEGIN;\n".encode("ascii"),"COMMIT;".encode("ascii"),5943,"a77b9581de08511fd26883c23323640e8367c9db3d4ac14834aa963240615145"),
 195:("supabase/migrations/20261022235500_preserve_legacy_profile_updates.sql",1605,"59ce0fe1611de838a3ce38a46be64d83d9b3a39f9a0b9fdc40033bf08c88422e","1a66ff7b16060847c080fe4343e776dedc7e0e97","".encode("ascii"),"".encode("ascii"),1605,"59ce0fe1611de838a3ce38a46be64d83d9b3a39f9a0b9fdc40033bf08c88422e"),
 196:("supabase/migrations/20261022235900_item_price_and_condition_bounds.sql",1756,"c7cd1a361072a17f0ec76e25b4ea522d162e1b57f96c620c906c04f38f8024d8","00c869c6643acba69ec11e5428eba27703fd67cd","".encode("ascii"),"".encode("ascii"),1756,"c7cd1a361072a17f0ec76e25b4ea522d162e1b57f96c620c906c04f38f8024d8"),
 197:("supabase/migrations/20261023000000_bound_public_signup_quota.sql",967,"3db566b7f4a8d832671f9f577b732b7f004f88e059acd58cc633cc0bcc46b09f","14553bea63bf6f35836e417d7cfee2138dbc8c17","".encode("ascii"),"".encode("ascii"),967,"3db566b7f4a8d832671f9f577b732b7f004f88e059acd58cc633cc0bcc46b09f"),
 198:("supabase/migrations/20261023100000_public_profile_completed_trades.sql",698,"def3bd5903ffc249f7c68ac1da54676b74cfad50d4a8752adaff34381b191dd9","dcbf913751861e3fd251bde0cfbae2b86026a292","".encode("ascii"),"".encode("ascii"),698,"def3bd5903ffc249f7c68ac1da54676b74cfad50d4a8752adaff34381b191dd9"),
 199:("supabase/migrations/20261023103000_blocked_profile_directory_access.sql",1086,"915dc5e9bd40efcf8f4fb6f21769e4563572464255452d93ca446e10145b9ce1","ad1771e39476967b541ce35d7345108a3ade8a81","".encode("ascii"),"".encode("ascii"),1086,"915dc5e9bd40efcf8f4fb6f21769e4563572464255452d93ca446e10145b9ce1")
}
ORDER=tuple(range(188,200))
class SourceHold(ValueError):pass
def ck(ok):
    if ok is not True:raise SourceHold("held source/ordinal")
def digest(b):return hashlib.sha256(b).hexdigest()
def admit(i,raw):
    ck(type(i)is int and i in PINS and type(raw)is bytes)
    _,n,h,g,pre,suf,m,k=PINS[i]
    ck(len(raw)==n and digest(raw)==h and hashlib.sha1(b"blob "+str(n).encode()+b"\0"+raw).hexdigest()==g)
    ck(bool(pre)==bool(suf))
    if pre:
        ck(raw.startswith(pre)and raw.endswith(suf) and n>len(pre)+len(suf))
        out=raw[len(pre):-len(suf)]
    else:out=raw
    ck(len(out)==m and digest(out)==k and out.endswith(b"\n"));return out
def read_source(root,i):
    ck(type(i)is int and i in PINS)
    base=Path(root);ck(base.is_absolute()and base.resolve(strict=True)==base)
    p=base/PINS[i][0];ck(p.resolve(strict=True)==p)
    st=p.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==PINS[i][1]);raw=p.read_bytes();admit(i,raw);return raw
def ordinal_after(verified,requested):
    ck(type(verified)is int and type(requested)is int and requested in ORDER and requested==verified+1)
    return requested
def run(*args,**kwargs):
    raise SourceHold("pure source module; no runtime authority")
