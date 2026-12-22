"""Offline admission-race QA. Pass an iosApp dir, [--swift <swiftc>].
Default: source-checked state projection, not a Swift build. --swift runs the actual
SignedHostState.refresh/clear/etc Swift source against a suspended in-memory admission port.
J2 is the intentional red control (specify its unchanged HypouKMPApp.swift with --app).
No network, credentials, Apple frameworks or app deployment.
"""
import argparse, pathlib, re, subprocess, tempfile, sys
P=argparse.ArgumentParser();P.add_argument("ios",type=pathlib.Path);P.add_argument("--app",type=pathlib.Path);P.add_argument("--swift");args=P.parse_args()
ios=args.ios;h=(ios/"AuthenticatedHost.swift").read_text();g=(ios/"HostJourneyGuard.swift").read_text();app=(args.app or ios/"HypouKMPApp.swift").read_text()
def body(src,start):
 p=src.index("{",src.index(start));d=1
 for i in range(p+1,len(src)):
  d+=int(src[i]=="{")-int(src[i]=="}")
  if not d:return src[p+1:i]
 raise ValueError(start)
is_new='final class HostSceneRoute' in g
req=lambda t,s: (t in s) or sys.exit("Unsupported source shape: "+t)
refresh=body(h,"func refresh(_ hint:"); guest=body(h,'Button("Explorar sem entrar")');openurl=body(app,'.onOpenURL')
for invariant in ['let stamp=generation','installation.graph.refresh(refreshHint:hint)','else{next?.close();return}','v.initialChoice=choice?.verified(for:next.userID)','v.choiceToReconfirm=retry.consume(for:next.userID,explicit:explicitRetry)','current=v']:req(invariant,refresh)
if is_new:
 req('state.chooseGuest();guest=installation.graph.guest()',guest);req('callbacks.receive(url)',openurl)
 receive=body(h,'func receive(_ value:URL)')
 assert receive.index('route.selectAccount()')<receive.index('url=value')
 req('route.selectGuest();generation += 1;discardChoice()',body(h,'func chooseGuest'))
 req('guard stamp==generation,route.accepts(sceneStamp)',refresh);req('if stamp==generation,route.accepts(sceneStamp)',refresh)
 req('!isGuest && stamp==revision',g);req('routeAtAdmission==callbacks.route.revision',h)
 req('if retryRoute != sceneStamp { discardChoice() }',refresh)
else:
 req('state.discardChoice();guest=installation.graph.guest()',guest);req('pendingURL=url',openurl)
 req('guard stamp==generation else{next?.close();return}',refresh)
# Default runner: source-constrained projection of the exact host guard and UI order.
if not args.swift:
 guarded='route.accepts(sceneStamp)' in refresh
 guardGuest='route.selectGuest()' in h and 'state.chooseGuest()' in guest
 guardCallback='callbacks.receive(url)' in openurl and ('route.selectAccount()' in h)
 nbad=0
 for name,explicit,action,error in [('first-guest',False,'guest',False),('retry-guest',True,'guest',False),('first-callback-consumed',False,'callback',False),('retry-callback-consumed',True,'callback',False),('guest-late-error',False,'guest',True),('callback-late-error',False,'callback',True),('no-interruption',False,None,False),('retry-same-owner',True,None,False)]:
  revision=0;gen=1;captured=(gen,revision)
  if action=='guest' and guardGuest:revision+=1;gen+=1
  if action=='callback' and guardCallback:revision+=1
  delivered=gen==captured[0] and (not guarded or revision==captured[1])
  expected=action is None;ok=delivered==expected;nbad+=not ok
  print(("PASS" if ok else "FAIL"),name,'delivery='+str(delivered),'expected='+str(expected))
 print("Source projection only; no Swift, KMP or iOS runtime.")
 sys.exit(1 if nbad else 0)
stub="""
import Foundation
protocol ObservableObject {}
@propertyWrapper struct Published<Value>{var wrappedValue: Value}
@MainActor final class HostMember {let userID:String; var closed=false;init(_ uid:String){userID=uid};func close(){closed=true}}
@MainActor final class MemberViews {let member:HostMember;var initialChoice:HostJourneyChoice?;var choiceToReconfirm:HostJourneyChoice?;var routeAtAdmission:UInt64?;init(member:HostMember,installation:InstalledHost)throws{self.member=member};func close(){member.close()}}
struct HostAdmission {static let shared=Self();func dropMember(currentOwner:String?,reportedOwner:String?)->Bool{currentOwner != nil && currentOwner != reportedOwner}}
class HostObservation {func cancel(){}}
enum Issue:Error {case offline}
@MainActor final class Graph{
 var blocked:[CheckedContinuation<HostMember?,Error>]=[]
 func refresh(refreshHint:String?)async throws->HostMember?{try await withCheckedThrowingContinuation{blocked.append($0)}}
 func observeInvalidation(_ callback:@escaping ()->Void)->HostObservation{HostObservation()}
 func retireAfterConfirmedBlock(member:HostMember,peerID:String)async throws->Bool{false}
 func wait()async{while blocked.isEmpty{await Task.yield()}}
 func release(_ result:Result<HostMember?,Error>){blocked.removeFirst().resume(with:result)}
}
@MainActor final class InstalledHost{let graph=Graph()}
"""
native='@MainActor final class SignedHostState: ObservableObject {'+body(h,'@MainActor final class SignedHostState:')+'}'
receipts=('@MainActor final class HostSceneCallbacks: ObservableObject {'+body(h,'@MainActor final class HostSceneCallbacks:')+'}') if is_new else ''
initial=('let c=HostSceneCallbacks();let s=SignedHostState(installation:i,route:c.route)' if is_new else 'let s=SignedHostState(installation:i)')
visit='s.chooseGuest()' if is_new else 's.discardChoice()'
callback='c.receive(URL(string:"app.hypou.nativepreview://auth-callback/onboarding")!);c.url=nil' if is_new else 's.discardChoice()'
test="""
@main struct QA{
 @MainActor static func run(_ kind:String,_ retry:Bool,_ fails:Bool)async->Bool{
 let i=InstalledHost();INITIAL
 let uid="A0000000-0000-4000-8000-000000000001",choice=HostJourneyChoice(owner:"A0000000-0000-4000-8000-000000000001",create:true)!
 s.refresh(uid,choice:choice);await i.graph.wait()
 if retry{i.graph.release(.failure(Issue.offline));while s.error==nil {await Task.yield()};s.refresh(nil,explicitRetry:true);await i.graph.wait()}
 let before=s.error
 if kind=="guest"{VISIT}else if kind=="callback"{CALLBACK}
 let late=HostMember(uid)
 i.graph.release(fails ? .failure(Issue.offline) : .success(late))
 for _ in 0..<100{await Task.yield()}
 if kind=="none" {return s.current?.member === late && (retry ? s.current?.choiceToReconfirm?.create : s.current?.initialChoice?.create)==true}
 if fails {return s.current==nil && (kind=="guest" ? s.error==nil : s.error==before)}
 return late.closed && s.current==nil
 }
 @MainActor static func main()async{var failed=0
 for (kind,retry,fails) in [("guest",false,false),("guest",true,false),("callback",false,false),("callback",true,false),("guest",false,true),("callback",false,true),("none",false,false),("none",true,false)]{
 let ok=await run(kind,retry,fails);print(ok ? "PASS":"FAIL",kind,retry,fails);if !ok{failed+=1}
 }
 if failed>0{exit(1)}
 }}
""".replace('INITIAL',initial).replace('VISIT',visit).replace('CALLBACK',callback)
with tempfile.TemporaryDirectory() as d:
 f=pathlib.Path(d)/"QA.swift";f.write_text(stub+'\n'+g+'\n'+receipts+'\n'+native+'\n'+test)
 exe=pathlib.Path(d)/"check";subprocess.run([args.swift,'-parse-as-library',str(f),'-o',str(exe)],check=True)
 sys.exit(subprocess.run([str(exe)],timeout=30).returncode)
