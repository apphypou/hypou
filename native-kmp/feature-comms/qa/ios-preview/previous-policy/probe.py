"""Run on unmodified source files at 1f6957e. Compiles real prev. reducers; isolates real Swift predicates.
No app network, fake HypouShared, Xcode or Apple Simulator. Supply baseline file directory and K2 jar dir.
"""
import hashlib, pathlib, subprocess, sys, tempfile, json
from pathlib import Path
src, jars=map(Path,sys.argv[1:3])
want={"CommsSession.kt":"5b47551d1e044ba7ec457679e753104bc13d73b8","CommsGateway.kt":"cf6ec17cb53d995585a3852641b1ba2f12e4d698","ChatMedia.kt":"a094205679ca35624bc04bfb4917c229405c25f0","CommsScreen.swift":"0623b9581566b6972f38a5c5b2a2263874573e04","ChatMediaControls.swift":"d6762f686d533063ddb3f5da228918291c757885"}
for name,expected in want.items():
    data=(src/name).read_bytes();assert hashlib.sha1(b"blob "+str(len(data)).encode()+b"\0"+data).hexdigest()==expected,name
screen=(src/"CommsScreen.swift").read_text()
media=(src/"ChatMediaControls.swift").read_text()
assert "engine.fail(r:req);sync();if !Task.isCancelled" in screen
assert "else if a.beginWrite(){row=try await service.sendUploaded(f)}" in media
assert "try await service.upload(f,bytes:bytes);a.uploadConfirmed()" in media
expr=screen.split("            if accepted || ",1)[1].split(" {pendingText[p.thread]",1)[0]
old_clear="accepted || "+expr
old_play=screen.split("let u=try await io.playbackURL(row);if ",1)[1].split("{play=ChatPlayItem",1)[0]
cp=":".join(map(str,sorted(jars.glob("*.jar"))))
with tempfile.TemporaryDirectory() as t:
    t=Path(t)
    subprocess.run(["java","-Xmx450m","-cp",cp,"org.jetbrains.kotlin.cli.jvm.K2JVMCompiler","-no-stdlib","-no-reflect","-classpath",cp,"-d",str(t/"classes"),*[str(src/f) for f in want if f.endswith(".kt")],str(Path(__file__).with_name("Probe.kt"))],check=True)
    output=subprocess.check_output(["java","-cp",str(t/"classes")+":"+cp,"app.hypou.comms.ProbeKt"],text=True)
    print(output,end="");assert "late_http_accepted=false pending_after_realtime=false same_thread=true" in output
    assert "cached_after_denial=1" in output and "old_eligible_write_after_leaving=true" in output
    # Execute the previous Swift receipt and playback condition verbatim, fed by the canonical event sequence above.
    p=t/"predicates.swift"
    p.write_text("struct R {var thread:String;var pending:String?=nil};struct Holder{var view:R};let view=R(thread:\"fixture\");let p=R(thread:\"fixture\");let state=Holder(view:view);let m=p;let accepted=false;var draft=\"segunda\";if "+old_clear+' {draft=""};print("next_draft_lost="+String(draft.isEmpty));print("stale_playback_accepted_on_return="+String('+old_play+"))")
    swiftout=subprocess.check_output(["swift",str(p)],text=True);print(swiftout,end="")
    assert "next_draft_lost=true" in swiftout and "stale_playback_accepted_on_return=true" in swiftout
print("PREVIOUS POLICY COUNTEREXAMPLES OBSERVED, synthetic local records only")
