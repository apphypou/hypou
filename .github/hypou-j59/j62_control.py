"""J62 exact digest-only omission152 + original153 in sterile PostgreSQL.
Only after same-run verified J61 through151. No provider/client, data or workers.
"""
import hashlib,os,re,stat
from pathlib import Path
import control as j59
import j61_control as old
import j61_catalog as catalog
import j61_shape as shape
import j62_policy as policy
import j62_rte_evolution as evolution

PINS={
152:("supabase/migrations/20260927125200_background_worker_schedule.sql",1545,"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","e2b90e56e4cdd269d41609ade79ba15e50b05f28"),
153:("supabase/migrations/20260927125300_rls_statement_identity.sql",903,"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209","a9bd994aff36e2398b0402091c1e67ef1ff1ef14"),
}
TRACE=frozenset(("151:base","152:digest_only","152:before","152:after","152:omission_verified","153:pre","153:rw_capture","153:rw_equal","153:evolution_ordinal","153:evolution_template","153:template_row","153:template_deparse","153:template_sublink","153:template_query_tag","153:template_query_fields","153:template_query_values","153:template_can_set_tag","153:template_jointree","153:template_target","153:template_function","153:policy_fields","153:policy_row_hold","153:policy_lexical_hold","153:policy_wrapped_hold","153:policy_transform_hold","153:policy_count_hold","153:policy_rte_evolution_hold","153:policy_affected_hold","153:policy_plan","153:source_possible","153:source_ack","153:post_capture_old","153:post_capture_absence","153:post_capture_ext","153:post_capture_147","153:post_capture_policy_read","153:post_read_uid","153:post_read_frame","153:post_transport_startup_nonzero_hold","153:post_transport_startup_exit127_hold","153:post_transport_read_eof_hold","153:post_transport_frame_invalid_hold","153:post_transport_deadline_hold","153:post_transport_pipe_closed_hold","153:post_read_oversize_hold","153:post_read_parse","153:post_capture_columns","153:post_capture_invariant","153:post_capture_keyset","153:post_capture_done","153:post_plan_repeat","153:post_policy_keyset","153:post_policy_compare","153:post_policy_proven","153:post_affected_exact","153:post_catalog_keyset","153:post_catalog_delta","153:post_policy_identity_hold","153:post_policy_unchanged_hold","153:post_policy_deparse_hold","153:post_using_ast_rte_eref_cols_hold","153:post_using_ast_rte_eref_hold","153:post_using_ast_rte_alias_hold","153:post_using_ast_rte_permissions_hold","153:post_using_ast_rte_relation_hold","153:post_using_ast_var_syntax_hold","153:post_using_ast_var_semantic_hold","153:post_using_ast_query_has_sublinks_hold","153:post_using_ast_query_targetlist_hold","153:post_using_ast_query_other_hold","153:post_using_ast_target_entry_hold","153:post_using_ast_sublink_hold","153:post_using_ast_func_callformat_hold","153:post_using_ast_func_hold","153:post_using_ast_operator_hold","153:post_using_ast_boolean_hold","153:post_using_ast_const_hold","153:post_using_ast_node_shape_hold","153:post_using_ast_field_directory_hold","153:post_using_ast_group_shape_hold","153:post_using_ast_null_shape_hold","153:post_using_ast_other_hold","153:post_check_ast_rte_eref_cols_hold","153:post_check_ast_rte_eref_hold","153:post_check_ast_rte_alias_hold","153:post_check_ast_rte_permissions_hold","153:post_check_ast_rte_relation_hold","153:post_check_ast_var_syntax_hold","153:post_check_ast_var_semantic_hold","153:post_check_ast_query_has_sublinks_hold","153:post_check_ast_query_targetlist_hold","153:post_check_ast_query_other_hold","153:post_check_ast_target_entry_hold","153:post_check_ast_sublink_hold","153:post_check_ast_func_callformat_hold","153:post_check_ast_func_hold","153:post_check_ast_operator_hold","153:post_check_ast_boolean_hold","153:post_check_ast_const_hold","153:post_check_ast_node_shape_hold","153:post_check_ast_field_directory_hold","153:post_check_ast_group_shape_hold","153:post_check_ast_null_shape_hold","153:post_check_ast_other_hold","153:post","153:commit_possible","153:commit_ack","153:verify","153:done"))|frozenset("153:post_policy_ordinal_%03d"%i for i in range(1,513))
check=old.check
def note(marker):
    check(marker in TRACE)
    data=f"J62:{marker}\n".encode("ascii")
    check(os.write(3,data)==len(data))
def marker(s,label):
    check(label in ("153:source","153:commit"))
    v=("J62:"+label).encode()
    s.write(b"SELECT '"+v+b"';\n")
    check(s.line(len(v)+1)==v+b"\n")
def source(root,i):
    check(type(i) is int and i in PINS)
    p,n,h,g=PINS[i];f=root/p
    check(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode) and f.stat().st_nlink==1)
    b=f.read_bytes()
    check(len(b)==n and b.endswith(b"\n") and hashlib.sha256(b).hexdigest()==h and hashlib.sha1(b"blob "+str(n).encode()+b"\0"+b).hexdigest()==g)
    return b
# No scheduler/HTTP/dispatcher exists. Namespace objects and dependencies
# remain absent and complete extension+namespace metadata stays invariant.
ABSENCE=b"""SELECT (
 NOT EXISTS(SELECT 1 FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname='dispatch_background_jobs')
 AND NOT EXISTS(SELECT 1 FROM pg_namespace n WHERE n.nspname IN ('net','cron') AND
   (EXISTS(SELECT 1 FROM pg_depend d WHERE d.refclassid='pg_namespace'::regclass AND d.refobjid=n.oid)
    OR EXISTS(SELECT 1 FROM pg_class c WHERE c.relnamespace=n.oid)
    OR EXISTS(SELECT 1 FROM pg_proc p WHERE p.pronamespace=n.oid)
    OR EXISTS(SELECT 1 FROM pg_type t WHERE t.typnamespace=n.oid)))
 AND to_regclass('net.http_request_queue') IS NULL AND to_regclass('net._http_response') IS NULL
 AND to_regclass('cron.job') IS NULL AND to_regclass('cron.job_run_details') IS NULL
 AND NOT EXISTS(SELECT 1 FROM pg_extension WHERE extname IN ('pg_cron','pg_net'))
 AND NOT EXISTS(SELECT 1 FROM public.background_jobs)
) IS TRUE;
"""
EXTENSIONS=b"""SELECT 'EXT:'||encode(sha256(convert_to(jsonb_build_array(
 (SELECT jsonb_agg(to_jsonb(e) ORDER BY e.oid) FROM pg_extension e),
 (SELECT jsonb_agg(to_jsonb(n) ORDER BY n.oid) FROM pg_namespace n WHERE n.nspname IN ('net','cron'))
)::text,'UTF8')),'hex');
"""
def quiet(_label):pass
def capture(s,root,readonly,invariants=None,emit=quiet):
    # The old #151 capture checks all expected table directory/row emptiness,
    # worker absence, stock/buckets, exact #151 source body/shape and catalog.
    emit("post_capture_old")
    snap,stock=old.capture(s,151,readonly,catalog,root,None if invariants is None else invariants[0])
    s.write(old.SCOPE)
    emit("post_capture_absence")
    old.scalar(s,ABSENCE)
    emit("post_capture_ext")
    s.write(EXTENSIONS);ext=s.line(69)
    check(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ext) is not None)
    # Prior #147 actual-proven scalar policy is the exact same-run AST template;
    # its existing policy is explicitly untouched by #153's source skip guard.
    emit("post_capture_147")
    old.scalar(s,shape.check_sql(147).encode())
    s.write(old.RESTORE)
    emit("post_capture_policy_read")
    oid,policies=policy.read(s,emit=emit)
    # Fixed catalog-only capture. Bind current physical columns, outer relation
    # IDs, built-in UUID equality identity and role to the same-run invariant.
    emit("post_capture_columns")
    s.write(old.SCOPE)
    s.write(evolution.COL_SQL);cols=evolution.parse_catalog(s.line(evolution.COL_CAP))
    s.write(old.RESTORE)
    emit("post_capture_invariant")
    inv=(stock,ext,oid,cols)
    if invariants is not None:check(inv==invariants)
    emit("post_capture_keyset")
    policy_keys={("policy",)+k for k in policies if k[0]=="public"}
    check(policy_keys=={k for k in snap if k[:2]==("policy","public")})
    emit("post_capture_done")
    return (snap,policies),inv
def sequence(root,sql153,connect):
    # No #152 source argument exists here. Only exact source153 is writable.
    def fresh(inv=None):
        with connect() as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
            v,newinv=capture(s,root,True,inv)
            s.write(b"ROLLBACK;\n");s.finish()
        return v,newinv
    current,inv=fresh()
    note("151:base")
    # Caller already hashed #152 bytes; no session sends them or creates any
    # synthetic dispatcher, marker, grant, extension, network or scheduling DDL.
    note("152:digest_only")
    pre,_=fresh(inv);check(pre==current);note("152:before")
    post,_=fresh(inv);check(post==pre);note("152:after")
    note("152:omission_verified")
    note("153:pre")
    with connect() as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
        note("153:rw_capture")
        before,_=capture(s,root,False,inv)
        note("153:rw_equal")
        check(before==post)
        want,affected=policy.plan(before[1],inv[2],inv[3],emit=lambda label:note("153:"+label))
        check(want and affected)
        note("153:policy_plan")
        note("153:source_possible")
        s.write(sql153);marker(s,"153:source");note("153:source_ack")
        try:
            after,_=capture(s,root,False,inv,emit=lambda label:note("153:"+label))
        except j59.TransportFault as e:
            # TransportFault category is source-defined finite enum only.
            note("153:post_transport_"+e.category+"_hold")
            raise
        changed=policy.prove(before[1],after[1],inv[2],inv[3],emit=lambda label:note("153:"+label))
        note("153:post_policy_proven")
        note("153:post_affected_exact")
        check(changed=={("policy",)+k for k in affected})
        b,a=before[0],after[0]
        note("153:post_catalog_keyset")
        check(set(b)==set(a))
        note("153:post_catalog_delta")
        check({k for k in b if b[k]!=a[k]}==changed)
        note("153:post")
        note("153:commit_possible")
        s.write(b"COMMIT;\n");marker(s,"153:commit");note("153:commit_ack");s.finish()
    readback,_=fresh(inv);check(readback==after)
    note("153:verify");note("153:done")
    return (152,153) # exact omission, then exact original, not equivalent production
def run(root,cid,work):
    root=Path(root).resolve(strict=True)
    # Digest-only #152 file admission, then discard bytes before opening session.
    check(len(source(root,152))==1545)
    sql153=source(root,153)
    try:return sequence(root,sql153,lambda:j59.Session(cid,work))
    except Exception:raise old.HOLD("J62 not verified; dispose without retry") from None
