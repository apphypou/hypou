"""Source-only bounded #202–205 admission. No database, subprocess, network, or caller.
Must remain held until actual raw 201 and independently verified full physical metadata gate.
"""
import hashlib
PINS=((202,"supabase/migrations/20261107222000_queue_abandoned_avatar_cleanup.sql",(1596,"d8a7535a279fb67f62e3e9b0aa18f8816c73812b48463d11b3e78f8eaffe9126","8aa04b79fa4f8c42d5f5fe46d9fb2332abd6aede",),((1,1,7,"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce","1775571fa7172420567aa60cc0d74a320a3de221",),(31,48,728,"9a25b8dcc53b126b27fdbca770cab80d0323d7cfd3876ae22255697b4e391d60","f4f295a71a74533b1fe03a8b929b1951d6ee025b",),(50,50,8,"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3","87ef767444198f9f726259786db121a8e2f5b6ea",),),(853,"5d612feadb3ab3aa7608b178d15f4f9e799d110b4a2c5685fab28771721ce90f","5e515833dbce96b5c1bb10bf2dea4c34d67f3d3d",),((353,"381a6b36507204d00141708a59482f62635acdc653abfd13335f3277a041acbe","31f89e2527dc1eada956c02c56ee1351e3ed43a5",),),),(203,"supabase/migrations/20261107223000_serialize_avatar_cleanup_and_publication.sql",(2109,"8021b77c4baea6a39373a90988435fa21457084f121880fdc1b19082b4960977","3214ea30983fd3e94d4d9142925211f0879eb2c8",),((1,1,7,"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce","1775571fa7172420567aa60cc0d74a320a3de221",),(59,59,8,"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3","87ef767444198f9f726259786db121a8e2f5b6ea",),),(2094,"a9a2fa7ea9a0bd333c23f8c1606693de764f4a1361b03ae995ebe136886a4fd1","1c8d4306178864e1030061eb21931ecce667d2e7",),((459,"3ae57662d9f4f84030fd0daf6de252ff3b5c45e8aa77bbb12b726eba30b6274e","8fc5b3db71a30d4e69155d0950f1aeaa3c160fbd",),(628,"32de30328e0d93673fc6fc3366bc5f5dbf9a26662d0167ca62d73f7419e644c6","9f8e4f446744d1698fc65f4f9da05372d66c9f8f",),),),(204,"supabase/migrations/20261107224000_retire_avatar_cleanup_paths.sql",(3231,"44e3a0764f06c214729cff13d103e818fc01f11270c38ca5405ff2b2a6c0a90c","b943fffa0c2584497eb94c145eb4035f81a3ff12",),((1,1,7,"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce","1775571fa7172420567aa60cc0d74a320a3de221",),(16,23,340,"1a5d51321b5367c736ff88503ff0855369f2aff33f86aa7b5204b24f3df76386","69123224fa192a89bfa90db75245de42cf37efa0",),(89,89,8,"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3","87ef767444198f9f726259786db121a8e2f5b6ea",),),(2876,"7a683731ac96d89b971e57c71942f00fad283bc169eda57a258fd606a4ff70c3","e6ec8c832b74b7fbb4d43bbfc31c0fe25253c5b0",),((91,"13c55a79d7e51b341328e1288fc5833be38dc0233eeb80f26770a627ae2745b1","59054f6a86eaeb064f12de69cc232ffc29ed8ad5",),(607,"9f73cc07e931d05fe46c1f25bb6ae77d8cc29a11be49cfee630b55058728948d","d687a5a07784f743656a307da32a1964dd02fd87",),(564,"d79e24022047f37598a2006e0c07ce3ffea88226e825ef53f07498fea999dc62","d68d14f91129ba4f93dfa59dab31d881d459a747",),(399,"4105ca0158544435bd58a72a987e7f9281c8bbf82b6be08b46296e3c1cd846b9","52e519f85c4cd23215a7ff1d8b7ef40cdc795b4a",),),),(205,"supabase/migrations/20261107225000_limit_avatar_deletion_to_workers.sql",(307,"4551728e0d6150da5d660ac6413e31c90836c2acb3ff3273fa92feb75303b505","20ecc4619a229966a2de2800bcb02f57dbd64149",),((1,1,7,"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce","1775571fa7172420567aa60cc0d74a320a3de221",),(9,9,8,"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3","87ef767444198f9f726259786db121a8e2f5b6ea",),),(292,"d9f694e21c174541e34fd89114e12648d721c633361631263f2cf043dfca4f78","a07b18e0d491321d437b181f2ec353b9912a72ef",),(),),)
def ck(value):
    if value is not True: raise ValueError("J79_source")
def pin(i):
    ck(type(i)is int and i in (202,203,204,205))
    return PINS[i-202]
def check(data,want):
    ck(type(data)is bytes and type(want)is tuple and len(want)==3 and len(data)==want[0])
    ck(hashlib.sha256(data).hexdigest()==want[1] and hashlib.sha1(b"blob "+str(len(data)).encode("ascii")+b"\0"+data).hexdigest()==want[2])
def admit(i,data):
    ordinal,path,original,omissions,derivative,bodies=pin(i)
    check(data,original)
    ck(data.startswith(b"BEGIN;\n") and data.endswith(b"COMMIT;\n") and b"\r"not in data and b"\0"not in data)
    lines=data.splitlines(keepends=True)
    ck(b"".join(lines)==data and all(line.endswith(b"\n")for line in lines))
    ck(omissions[0][:2]==(1,1)and omissions[-1][:2]==(len(lines),len(lines)))
    ck(len(omissions)==(3 if i in(202,204)else 2))
    merged=[];last=0
    for start,end,n,sha,git in omissions:
        ck(type(start)is int and type(end)is int and 0<=last<start<=end<=len(lines))
        check(b"".join(lines[start-1:end]),(n,sha,git))
        merged.extend(lines[last:start-1]);last=end
    merged.extend(lines[last:])
    out=b"".join(merged)
    check(out,derivative)
    segments=out.split(b"$$")
    ck(len(segments)==2*len(bodies)+1)
    for b,want in zip(segments[1::2],bodies):check(b,want)
    return out
def run(*_):
    raise ValueError("Held until actual raw 201 and exact inherited catalog gates")
