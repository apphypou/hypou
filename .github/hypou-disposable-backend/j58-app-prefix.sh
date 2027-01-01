#!/usr/bin/env bash
# Blank official platform then sterile #1/#3 app-schema tranche only, exact stock policy hook gate. No app request, fixture/account or provider.
set -Eeuo pipefail
umask 077
[[ ${GITHUB_ACTIONS:-} = true && ${RUNNER_ENVIRONMENT:-} = github-hosted && ${RUNNER_OS:-} = Linux && ${RUNNER_ARCH:-} = X64 ]]
[[ ${GITHUB_REPOSITORY:-} = apphypou/hypou && ${GITHUB_REF:-} = refs/heads/kmp-native/j79-205-sterile && ${GITHUB_RUN_ATTEMPT:-} = 1 && ${GITHUB_RUN_ID:-} =~ ^[0-9]{1,18}$ ]]
# The exact four reviewed historical SQL files are the only app inputs. The
# independent local verifier admits no other checkout files or symlinks.
[[ ! -e native-kmp && ! -e .env && ! -L .env ]]
r="$RUNNER_TEMP/hypou-j58-receipt"; mkdir -- "$r"
w=$(mktemp -d /tmp/h42a.XXXXXXXX)
suffix=${w##*.}; bridge="h42a${suffix,,}"; net="hypou42a-$suffix"; cname="hypou42a-probe-$suffix"; mark="hypou42a-$suffix"
pin='supabase/postgres@sha256:b38355ed43f018c7860fb358c76e890692f2421895ab735f3b4538a318f22f16'
stage=prepare; ver_ok=false; network_ok=false; filter_ok=false; config_ok=false; route_ok=false; probe_ok=false; clean=false; v6_disabled=false
container_started=false; db_started=false; db_ready=false; workers_off=false; no_tcp=false; base_roles=false; auth_schema=false; storage_schema=false; auth_table=false; storage_table=false; auth_count=null; pg_major=0; pg_version_num=0; extension_packages=false
tcp_listener_class=not_observed; no_app_tcp=false; dns_only=false; dns_owner_verified=false; dns_nat_verified=false; listener_signature=''; initial_listener_signature=''
startup_observation=not_started; temporary_pid_seen=false; final_pid1_seen=false; final_comm=not_observed
mailpin='axllent/mailpit@sha256:13de4ffbd28f3089be6dff32afbc8210edb5a593d738fa877ae7272cc73aeb67'
mname="hypou42a-mail-$suffix"; mid=''; subnet=''; dbip=''; mailip=''; authip=''; restip=''; rest_reserved=false; rest_role_identity=false; rest_role_scram=false; rest_role_same=false; hid=''; rid=''; rest_started=false; rest_holder_config=false; rest_four_members=false; rest_filters=false; rest_config=false; rest_process=false; rest_sockets=false; rest_live=false; rest_ready=false; rest_db=false; rest_removed=false; rest_holder_removed=false; storageip=''; storage_reserved=false; storage_role_identity=false; storage_role_scram=false; storage_role_same=false; sid=''; storage_config=false; storage_three_members=false; storage_process=false; storage_egress=false; storage_migrated=false; storage_history=false; storage_empty=false; storage_removed=false; storage_phase=migrate; storage_gate=''; storage_runtime_config=false; storage_runtime_isolation=false; storage_runtime_started=false; storage_runtime_listener=false; storage_runtime_status=false; storage_runtime_health=false; storage_runtime_db=false; storage_history_same=false; storage_runtime_file_state=not_observed; storage_runtime_removed=false
app_post_pair=false; app_post_workers=false; app_post_base=false; app_post_catalogs=false; app_post_metadata=false; app_post_rows=false; app_post_mail=false; app_post_tcp_empty=null; app_post_active=false; app_prefix_states="---------------------------------------------------------------------------------------------------------------------------------------"; app_prefix_attempted=0; app_prefix_committed=0; app_prefix_metadata_verified=0; app_prefix_omitted=0; app_prefix_last_verified=0; app_prefix_complete=false; app_d128_attempted=false; app_d128_committed=false; app_d128_verified=false; app_d128_source_sha=not_verified; app_d128_candidate_sha=not_verified; app_131_omission=false; app_131_candidate_sha=not_verified; app_133_marker_state=not_observed; app_133_pipeline_ok=false; app_133_commit_outcome=not_attempted; app_130_marker_state=not_observed; app_130_pipeline_ok=false; app_130_commit_outcome=not_attempted; app_119_marker_state=not_observed; app_119_pipeline_ok=false; app_119_commit_outcome=not_attempted; app_no_pgcron_verified=false; app_d115_attempted=false; app_d115_committed=false; app_d115_verified=false; app_d115_source_sha=not_verified; app_d115_candidate_sha=not_verified; app_d112_attempted=false; app_d112_committed=false; app_d112_verified=false; app_d112_source_sha=not_verified; app_d112_candidate_sha=not_verified; app_notify109_pre_verified=false; app_notify109_committed=false; app_notify109_post_verified=false; app_102_marker_state=not_observed; app_102_pipeline_ok=false; app_102_commit_outcome=not_attempted; app_no_pgnet_verified=false; app_d90_attempted=false; app_d90_committed=false; app_d90_verified=false; app_d90_source_sha=not_verified; app_d90_candidate_sha=not_verified; app_d92_attempted=false; app_d92_committed=false; app_d92_verified=false; app_d92_source_sha=not_verified; app_d92_candidate_sha=not_verified;  app_derivative_attempted=false; app_derivative_committed=false; app_derivative_verified=false; app_derivative_source_sha=not_verified; app_derivative_candidate_sha=not_verified; app_stock_policy_hook=false; app_sources_verified=false; app_preflight=false; app_1_applied=false; app_1_post=false; app_2_omitted=false; app_3_applied=false; app_3_post=false; app_4_omitted=false; app_any=false; app_replay_attempted=false; app_tranche_verified=false
db_private_listener=false; hba_ok=false; bootstrap_scram=false; auth_role_identity=false; reserved_auth_ip=false
mail_started=false; mail_config_ok=false; mail_sockets_ok=false; mail_ready=false; cross_peer_http=false; mail_count=null; two_members=false; disjoint_subnet=false; db_udp_ok=false; db_isolation_ok=false; two_service_isolation_ok=false
netid=''; cid=''; ifindex=''; owned_rules=()
aid=''; aname="hypou42a-auth-$suffix"
authpin='supabase/gotrue@sha256:b782026e322b3a6926c36cf2037b3d68e2a821f76e0c3fc5548d9cef47f395dd'
auth_phase=migrate; auth_gate=''
auth_runtime_config=false; auth_runtime_isolation=false; auth_runtime_started=false; auth_runtime_listener=false; auth_runtime_health=false; auth_runtime_db=false; auth_history_unchanged=false; auth_runtime_removed=false
auth_config_ok=false; auth_three_members=false; auth_egress_ok=false; auth_role_password=false; auth_role_same=false; auth_migrated=false; auth_history_ok=false; auth_empty=false; auth_removed=false
docker(){ env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" docker --host unix:///var/run/docker.sock "$@"; }
rule(){ local bin=$1 op=$2 chain=$3; shift 3; sudo -n "$bin" -w 4 "$op" "$chain" "$@" -m comment --comment "$mark" -j DROP; }
absent_bridge(){ ip -j link show | python3 -c 'import json,sys; assert sys.argv[1] not in {i["ifname"] for i in json.load(sys.stdin)}' "$bridge"; }
cleanup(){
  local rc=$? i rec bin chain spec cleanup_ok=true
  trap - EXIT; set +e
  # Keep blocking rules installed until all owned probes and bridge are gone.
  if [[ $sid =~ ^[a-f0-9]{64}$ && "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$sid" 2>/dev/null)" = "$mark" ]]; then
    docker rm -fv "$sid" >/dev/null 2>&1 || cleanup_ok=false
  elif [[ -n $sid ]]; then cleanup_ok=false; fi

  for id in "$rid" "$hid"; do
    if [[ $id =~ ^[a-f0-9]{64}$ && "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$id" 2>/dev/null)" = "$mark" ]]; then
      docker rm -fv "$id" >/dev/null 2>&1 || cleanup_ok=false
    elif [[ -n $id ]]; then cleanup_ok=false; fi
  done

  if [[ $aid =~ ^[a-f0-9]{64}$ && "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$aid" 2>/dev/null)" = "$mark" ]]; then
    docker rm -fv "$aid" >/dev/null 2>&1 || cleanup_ok=false
  elif [[ -n $aid ]]; then cleanup_ok=false; fi
  if [[ $mid =~ ^[a-f0-9]{64}$ && "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$mid" 2>/dev/null)" = "$mark" ]]; then
    docker rm -fv "$mid" >/dev/null 2>&1 || cleanup_ok=false
  elif [[ -n $mid ]]; then cleanup_ok=false; fi
  if [[ $cid =~ ^[a-f0-9]{64}$ && "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid" 2>/dev/null)" = "$mark" ]]; then
    docker rm -fv "$cid" >/dev/null 2>&1 || cleanup_ok=false
  elif [[ -n $cid ]]; then cleanup_ok=false; fi
  if [[ $netid =~ ^[a-f0-9]{64}$ && "$(docker network inspect -f '{{index .Labels "hypou.probe"}}' "$netid" 2>/dev/null)" = "$mark" ]]; then
    docker network rm "$netid" >/dev/null 2>&1 || cleanup_ok=false
  elif [[ -n $netid ]]; then cleanup_ok=false; fi
  if [[ $cleanup_ok = true ]] && absent_bridge >/dev/null 2>&1; then
    for ((i=${#owned_rules[@]}-1;i>=0;i--)); do
      read -ra rec <<<"${owned_rules[i]}"; bin=${rec[0]}; chain=${rec[1]}; spec=("${rec[@]:2}")
      rule "$bin" -D "$chain" "${spec[@]}" >/dev/null 2>&1 || cleanup_ok=false
      if rule "$bin" -C "$chain" "${spec[@]}" >/dev/null 2>&1; then cleanup_ok=false; fi
    done
  else cleanup_ok=false; fi
  if [[ "$w" =~ ^/tmp/h42a[.][A-Za-z0-9]{8}$ && -d "$w" && ! -L "$w" ]]; then
    rm -rf --one-file-system -- "$w" || cleanup_ok=false
  else cleanup_ok=false; fi
  if [[ $cleanup_ok = true && ! -e $w ]]; then clean=true; else rc=1; fi
  if [[ $rc = 0 && $clean = true && $stage = passed && $probe_ok = true && $app_prefix_complete = true && ${j59_stock_exact:-false} = true && ${j59_transport_complete:-false} = true && -n ${j59_result:-} ]]; then
    printf '%s\n' "$j59_result" >"$r/observed.json" || rc=1
    if [[ $rc = 0 && ${j59_scope_complete:-false} = true && ${j60_scope_complete:-false} = true && ${j61_scope_complete:-false} = true && ${j62_scope_complete:-false} = true && ${j63_scope_complete:-false} = true && ${j64_scope_complete:-false} = true && ${j65_scope_complete:-false} = true && ${j66_scope_complete:-false} = true && ${j67_scope_complete:-false} = true && ${j68_scope_complete:-false} = true && ${j69_scope_complete:-false} = true && ${j70_scope_complete:-false} = true && ${j71_scope_complete:-false} = true && ${j72_scope_complete:-false} = true && ${j73_scope_complete:-false} = true && ${j74_scope_complete:-false} = true && ${j75_scope_complete:-false} = true && ${j76_scope_complete:-false} = true && ${j77_scope_complete:-false} = true && ${j78_scope_complete:-false} = true && ${j79_scope_complete:-false} = true ]]; then
      printf '%s\n' '{"lastVerifiedOrdinal":155,"baselineObserved":153,"appliedOriginalOrdinals":[153,155],"appliedAnchoredDerivativeOrdinals":[154],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"platformAutomaticLocalNotifyHooksOnly":true,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-anchored-derivative-and-explicit-omission","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false}' >"$r/schema-155-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":157,"baselineObserved":155,"appliedOriginalOrdinals":[153,155,156],"appliedAnchoredDerivativeOrdinals":[154,157],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-and-anchored-derivatives","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true}' >"$r/schema-157-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":160,"baselineObserved":157,"appliedOriginalOrdinals":[153,155,156,158,159,160],"appliedAnchoredDerivativeOrdinals":[154,157],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-and-anchored-derivatives-and-sterile-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true}' >"$r/schema-160-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":165,"baselineObserved":160,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165],"appliedAnchoredDerivativeOrdinals":[154,157],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-and-sterile-bucket-and-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true}' >"$r/schema-165-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":166,"baselineObserved":165,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166],"appliedAnchoredDerivativeOrdinals":[154,157],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-bucket-and-adaptive-feed-body","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":false}' >"$r/schema-166-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":167,"baselineObserved":166,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166],"appliedAnchoredDerivativeOrdinals":[154,157,167],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-private-item-media","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":false}' >"$r/schema-167-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":169,"baselineObserved":167,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166,169],"appliedAnchoredDerivativeOrdinals":[154,157,167,168],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-coordinate-and-match-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":true,"original168SourceBytes":1349,"original168SourceSHA256":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","original168SqlSent":false,"omitted168WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[26,26],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived168Bytes":1334,"derived168SHA256":"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd","derived168WrapperOnlyVerified":true,"original169SourceBytes":1019,"original169SourceSHA256":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","sameRunBaseline167Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBucketProjectionVerified":true,"coordinateEmptyUpdateSafetyAndNoStatementTriggerOrRuleVerified":true,"coordinateInvokerRoutineAndExactTwoTriggerMetadataVerified":true,"matchCursorIndexesAndInvokerCountsRoutineVerified":true,"publicDefaultAclInvariantVerified":true,"bothCommitAndFreshReadbackVerified":true,"ordinal170SqlSent":false}' >"$r/schema-169-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":170,"baselineObserved":169,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166,169],"appliedAnchoredDerivativeOrdinals":[154,157,167,168,170],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-coordinate-and-match-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":true,"original168SourceBytes":1349,"original168SourceSHA256":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","original168SqlSent":false,"omitted168WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[26,26],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived168Bytes":1334,"derived168SHA256":"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd","derived168WrapperOnlyVerified":true,"original169SourceBytes":1019,"original169SourceSHA256":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","sameRunBaseline167Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBucketProjectionVerified":true,"coordinateEmptyUpdateSafetyAndNoStatementTriggerOrRuleVerified":true,"coordinateInvokerRoutineAndExactTwoTriggerMetadataVerified":true,"matchCursorIndexesAndInvokerCountsRoutineVerified":true,"publicDefaultAclInvariantVerified":true,"bothCommitAndFreshReadbackVerified":true,"ordinal170SqlSent":true,"original170SourceBytes":2921,"original170SourceSHA256":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","original170SqlSent":false,"omitted170WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[74,74],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived170Bytes":2906,"derived170SHA256":"12764843bcd72423ba6aeb35c3bd85f3e66a6470ad44805a9c457aea0360cd8f","derived170WrapperOnlyVerified":true,"sameRunBaseline169Verified":true,"messageTableUpdateRemovedAndReadAtOnlyScopedUpdateVerified":true,"messageFiveInsertColumnsPreservedVerified":true,"messageMutationGuardBodyOnlyVerified":true,"waitlistRoutineJsonbNewOidAndExactAclVerified":true,"databaseUptimeRoutineServiceOwnerOnlyDormantVerified":true,"samePublicDefaultAclInvariant170Verified":true,"sameFourPhysicalPolicyIdentitiesAndThreePrivateBuckets170Verified":true,"derived170CommitAndFreshReadbackVerified":true,"ordinal171SqlSent":false}' >"$r/schema-170-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":171,"baselineObserved":170,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166,169,171],"appliedAnchoredDerivativeOrdinals":[154,157,167,168,170],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-item-inventory-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":true,"original168SourceBytes":1349,"original168SourceSHA256":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","original168SqlSent":false,"omitted168WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[26,26],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived168Bytes":1334,"derived168SHA256":"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd","derived168WrapperOnlyVerified":true,"original169SourceBytes":1019,"original169SourceSHA256":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","sameRunBaseline167Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBucketProjectionVerified":true,"coordinateEmptyUpdateSafetyAndNoStatementTriggerOrRuleVerified":true,"coordinateInvokerRoutineAndExactTwoTriggerMetadataVerified":true,"matchCursorIndexesAndInvokerCountsRoutineVerified":true,"publicDefaultAclInvariantVerified":true,"bothCommitAndFreshReadbackVerified":true,"ordinal170SqlSent":true,"original170SourceBytes":2921,"original170SourceSHA256":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","original170SqlSent":false,"omitted170WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[74,74],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived170Bytes":2906,"derived170SHA256":"12764843bcd72423ba6aeb35c3bd85f3e66a6470ad44805a9c457aea0360cd8f","derived170WrapperOnlyVerified":true,"sameRunBaseline169Verified":true,"messageTableUpdateRemovedAndReadAtOnlyScopedUpdateVerified":true,"messageFiveInsertColumnsPreservedVerified":true,"messageMutationGuardBodyOnlyVerified":true,"waitlistRoutineJsonbNewOidAndExactAclVerified":true,"databaseUptimeRoutineServiceOwnerOnlyDormantVerified":true,"samePublicDefaultAclInvariant170Verified":true,"sameFourPhysicalPolicyIdentitiesAndThreePrivateBuckets170Verified":true,"derived170CommitAndFreshReadbackVerified":true,"ordinal171SqlSent":true,"original171SourceBytes":21054,"original171SourceSHA256":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","sameRunBaseline170Verified":true,"inventoryEmptyDmlAndNoApplicableStatementTriggerRuleOrForeignKeyVerified":true,"inventoryExactColumnDefaultsAndConstraintsVerified":true,"inventoryCompositeReservationPrimaryKeyVerified":true,"historicalStoragePolicyItems20RtePreservedAndActualItems23Verified":true,"inventoryExactRoutineAndTriggerMetadataVerified":true,"sameMessageScopedAclAndPublicDefaults171Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets171Verified":true,"original171CommitAndFreshReadbackVerified":true,"ordinal172SqlSent":false}' >"$r/schema-171-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":175,"baselineObserved":171,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166,169,171,172,174,175],"appliedAnchoredDerivativeOrdinals":[154,157,167,168,170,173],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-item-inventory-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":true,"original168SourceBytes":1349,"original168SourceSHA256":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","original168SqlSent":false,"omitted168WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[26,26],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived168Bytes":1334,"derived168SHA256":"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd","derived168WrapperOnlyVerified":true,"original169SourceBytes":1019,"original169SourceSHA256":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","sameRunBaseline167Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBucketProjectionVerified":true,"coordinateEmptyUpdateSafetyAndNoStatementTriggerOrRuleVerified":true,"coordinateInvokerRoutineAndExactTwoTriggerMetadataVerified":true,"matchCursorIndexesAndInvokerCountsRoutineVerified":true,"publicDefaultAclInvariantVerified":true,"bothCommitAndFreshReadbackVerified":true,"ordinal170SqlSent":true,"original170SourceBytes":2921,"original170SourceSHA256":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","original170SqlSent":false,"omitted170WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[74,74],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived170Bytes":2906,"derived170SHA256":"12764843bcd72423ba6aeb35c3bd85f3e66a6470ad44805a9c457aea0360cd8f","derived170WrapperOnlyVerified":true,"sameRunBaseline169Verified":true,"messageTableUpdateRemovedAndReadAtOnlyScopedUpdateVerified":true,"messageFiveInsertColumnsPreservedVerified":true,"messageMutationGuardBodyOnlyVerified":true,"waitlistRoutineJsonbNewOidAndExactAclVerified":true,"databaseUptimeRoutineServiceOwnerOnlyDormantVerified":true,"samePublicDefaultAclInvariant170Verified":true,"sameFourPhysicalPolicyIdentitiesAndThreePrivateBuckets170Verified":true,"derived170CommitAndFreshReadbackVerified":true,"ordinal171SqlSent":true,"original171SourceBytes":21054,"original171SourceSHA256":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","sameRunBaseline170Verified":true,"inventoryEmptyDmlAndNoApplicableStatementTriggerRuleOrForeignKeyVerified":true,"inventoryExactColumnDefaultsAndConstraintsVerified":true,"inventoryCompositeReservationPrimaryKeyVerified":true,"historicalStoragePolicyItems20RtePreservedAndActualItems23Verified":true,"inventoryExactRoutineAndTriggerMetadataVerified":true,"sameMessageScopedAclAndPublicDefaults171Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets171Verified":true,"original171CommitAndFreshReadbackVerified":true,"ordinal172SqlSent":true,"sameRunBaseline171Verified":true,"baseline171LedgerSHA256":"6645e58479d177c1599fb68839ea41696bd815595f0cbcb337c2de1ce5dc6f51","original172SourceBytes":3146,"original172SourceSHA256":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","original173SqlSent":false,"original173SourceBytes":1142,"original173SourceSHA256":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","derived173Bytes":1127,"derived173SHA256":"9a3f923ec775e74b31de0218456159383b12a11287eb8db88e9a54bcf1256a3e","original174SourceBytes":1414,"original174SourceSHA256":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","original175SourceBytes":995,"original175SourceSHA256":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","ordinal174SqlSent":true,"ordinal175SqlSent":true,"backgroundJobKindExactFiveAndDormantCleanupDefinitions172Verified":true,"imageCleanupRoutineAndExactPhysicalStoragePolicy173Verified":true,"releaseDeletedTradeInventoryTriggerAndEmptyRepair174Verified":true,"videoCleanupRoutineAndExactPhysicalStoragePolicy175Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets175Verified":true,"samePublicDefaultAclAndPriorMetadata175Verified":true,"allFourOrdinalCommitAndFreshReadbackVerified":true,"ordinal176SqlSent":false}' >"$r/schema-175-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":180,"baselineObserved":175,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166,169,171,172,174,175,179,180],"appliedAnchoredDerivativeOrdinals":[154,157,167,168,170,173,176,177,178],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-item-inventory-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":true,"original168SourceBytes":1349,"original168SourceSHA256":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","original168SqlSent":false,"omitted168WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[26,26],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived168Bytes":1334,"derived168SHA256":"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd","derived168WrapperOnlyVerified":true,"original169SourceBytes":1019,"original169SourceSHA256":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","sameRunBaseline167Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBucketProjectionVerified":true,"coordinateEmptyUpdateSafetyAndNoStatementTriggerOrRuleVerified":true,"coordinateInvokerRoutineAndExactTwoTriggerMetadataVerified":true,"matchCursorIndexesAndInvokerCountsRoutineVerified":true,"publicDefaultAclInvariantVerified":true,"bothCommitAndFreshReadbackVerified":true,"ordinal170SqlSent":true,"original170SourceBytes":2921,"original170SourceSHA256":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","original170SqlSent":false,"omitted170WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[74,74],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived170Bytes":2906,"derived170SHA256":"12764843bcd72423ba6aeb35c3bd85f3e66a6470ad44805a9c457aea0360cd8f","derived170WrapperOnlyVerified":true,"sameRunBaseline169Verified":true,"messageTableUpdateRemovedAndReadAtOnlyScopedUpdateVerified":true,"messageFiveInsertColumnsPreservedVerified":true,"messageMutationGuardBodyOnlyVerified":true,"waitlistRoutineJsonbNewOidAndExactAclVerified":true,"databaseUptimeRoutineServiceOwnerOnlyDormantVerified":true,"samePublicDefaultAclInvariant170Verified":true,"sameFourPhysicalPolicyIdentitiesAndThreePrivateBuckets170Verified":true,"derived170CommitAndFreshReadbackVerified":true,"ordinal171SqlSent":true,"original171SourceBytes":21054,"original171SourceSHA256":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","sameRunBaseline170Verified":true,"inventoryEmptyDmlAndNoApplicableStatementTriggerRuleOrForeignKeyVerified":true,"inventoryExactColumnDefaultsAndConstraintsVerified":true,"inventoryCompositeReservationPrimaryKeyVerified":true,"historicalStoragePolicyItems20RtePreservedAndActualItems23Verified":true,"inventoryExactRoutineAndTriggerMetadataVerified":true,"sameMessageScopedAclAndPublicDefaults171Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets171Verified":true,"original171CommitAndFreshReadbackVerified":true,"ordinal172SqlSent":true,"sameRunBaseline171Verified":true,"baseline171LedgerSHA256":"6645e58479d177c1599fb68839ea41696bd815595f0cbcb337c2de1ce5dc6f51","original172SourceBytes":3146,"original172SourceSHA256":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","original173SqlSent":false,"original173SourceBytes":1142,"original173SourceSHA256":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","derived173Bytes":1127,"derived173SHA256":"9a3f923ec775e74b31de0218456159383b12a11287eb8db88e9a54bcf1256a3e","original174SourceBytes":1414,"original174SourceSHA256":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","original175SourceBytes":995,"original175SourceSHA256":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","ordinal174SqlSent":true,"ordinal175SqlSent":true,"backgroundJobKindExactFiveAndDormantCleanupDefinitions172Verified":true,"imageCleanupRoutineAndExactPhysicalStoragePolicy173Verified":true,"releaseDeletedTradeInventoryTriggerAndEmptyRepair174Verified":true,"videoCleanupRoutineAndExactPhysicalStoragePolicy175Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets175Verified":true,"samePublicDefaultAclAndPriorMetadata175Verified":true,"allFourOrdinalCommitAndFreshReadbackVerified":true,"ordinal176SqlSent":true,"sameRunBaseline175Verified":true,"baseline175LedgerSHA256":"38047cc302c9cf802350da67d915da88f04af12a7be6ec70b08c3bd6dbdfd835","original176SqlSent":false,"original176SourceBytes":175,"original176SourceSHA256":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","derived176Bytes":160,"derived176SHA256":"47951ffa94cf602bd3aaf7f7f664c9d635b244d5c45a2889ddff1c777476e28a","original177SqlSent":false,"original177SourceBytes":499,"original177SourceSHA256":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","derived177Bytes":484,"derived177SHA256":"65fe86b1e0baee673f4472195914460fc172f3bd6ae40086eb3f5f6c8f2c73fe","original178SqlSent":false,"original178SourceBytes":103,"original178SourceSHA256":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","derived178Bytes":88,"derived178SHA256":"a8447783d3453a7da429294af5d19816a8df6b63110cb6b51ee98d57283a63f3","original179SourceBytes":1729,"original179SourceSHA256":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","original180SourceBytes":282,"original180SourceSHA256":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","ordinal179SqlSent":true,"ordinal180SqlSent":true,"dormantCallExpiryServiceOnly176Verified":true,"statusHelperExactAclAndStoredBody177Verified":true,"legacyWaitlistPositionServiceOnly178Verified":true,"publicRatingsRoutineExactBody179Verified":true,"legacyNearbyRoutineExactAclAndDefaults180Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets180Verified":true,"samePriorMetadataAndPublicDefaultAcl180Verified":true,"allFiveOrdinalCommitAndFreshReadbackVerified":true,"ordinal181SqlSent":false}' >"$r/schema-180-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":186,"baselineObserved":180,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166,169,171,172,174,175,179,180,181,182,183,184,185,186],"appliedAnchoredDerivativeOrdinals":[154,157,167,168,170,173,176,177,178],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-item-inventory-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":true,"original168SourceBytes":1349,"original168SourceSHA256":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","original168SqlSent":false,"omitted168WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[26,26],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived168Bytes":1334,"derived168SHA256":"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd","derived168WrapperOnlyVerified":true,"original169SourceBytes":1019,"original169SourceSHA256":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","sameRunBaseline167Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBucketProjectionVerified":true,"coordinateEmptyUpdateSafetyAndNoStatementTriggerOrRuleVerified":true,"coordinateInvokerRoutineAndExactTwoTriggerMetadataVerified":true,"matchCursorIndexesAndInvokerCountsRoutineVerified":true,"publicDefaultAclInvariantVerified":true,"bothCommitAndFreshReadbackVerified":true,"ordinal170SqlSent":true,"original170SourceBytes":2921,"original170SourceSHA256":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","original170SqlSent":false,"omitted170WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[74,74],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived170Bytes":2906,"derived170SHA256":"12764843bcd72423ba6aeb35c3bd85f3e66a6470ad44805a9c457aea0360cd8f","derived170WrapperOnlyVerified":true,"sameRunBaseline169Verified":true,"messageTableUpdateRemovedAndReadAtOnlyScopedUpdateVerified":true,"messageFiveInsertColumnsPreservedVerified":true,"messageMutationGuardBodyOnlyVerified":true,"waitlistRoutineJsonbNewOidAndExactAclVerified":true,"databaseUptimeRoutineServiceOwnerOnlyDormantVerified":true,"samePublicDefaultAclInvariant170Verified":true,"sameFourPhysicalPolicyIdentitiesAndThreePrivateBuckets170Verified":true,"derived170CommitAndFreshReadbackVerified":true,"ordinal171SqlSent":true,"original171SourceBytes":21054,"original171SourceSHA256":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","sameRunBaseline170Verified":true,"inventoryEmptyDmlAndNoApplicableStatementTriggerRuleOrForeignKeyVerified":true,"inventoryExactColumnDefaultsAndConstraintsVerified":true,"inventoryCompositeReservationPrimaryKeyVerified":true,"historicalStoragePolicyItems20RtePreservedAndActualItems23Verified":true,"inventoryExactRoutineAndTriggerMetadataVerified":true,"sameMessageScopedAclAndPublicDefaults171Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets171Verified":true,"original171CommitAndFreshReadbackVerified":true,"ordinal172SqlSent":true,"sameRunBaseline171Verified":true,"baseline171LedgerSHA256":"6645e58479d177c1599fb68839ea41696bd815595f0cbcb337c2de1ce5dc6f51","original172SourceBytes":3146,"original172SourceSHA256":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","original173SqlSent":false,"original173SourceBytes":1142,"original173SourceSHA256":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","derived173Bytes":1127,"derived173SHA256":"9a3f923ec775e74b31de0218456159383b12a11287eb8db88e9a54bcf1256a3e","original174SourceBytes":1414,"original174SourceSHA256":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","original175SourceBytes":995,"original175SourceSHA256":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","ordinal174SqlSent":true,"ordinal175SqlSent":true,"backgroundJobKindExactFiveAndDormantCleanupDefinitions172Verified":true,"imageCleanupRoutineAndExactPhysicalStoragePolicy173Verified":true,"releaseDeletedTradeInventoryTriggerAndEmptyRepair174Verified":true,"videoCleanupRoutineAndExactPhysicalStoragePolicy175Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets175Verified":true,"samePublicDefaultAclAndPriorMetadata175Verified":true,"allFourOrdinalCommitAndFreshReadbackVerified":true,"ordinal176SqlSent":true,"sameRunBaseline175Verified":true,"baseline175LedgerSHA256":"38047cc302c9cf802350da67d915da88f04af12a7be6ec70b08c3bd6dbdfd835","original176SqlSent":false,"original176SourceBytes":175,"original176SourceSHA256":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","derived176Bytes":160,"derived176SHA256":"47951ffa94cf602bd3aaf7f7f664c9d635b244d5c45a2889ddff1c777476e28a","original177SqlSent":false,"original177SourceBytes":499,"original177SourceSHA256":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","derived177Bytes":484,"derived177SHA256":"65fe86b1e0baee673f4472195914460fc172f3bd6ae40086eb3f5f6c8f2c73fe","original178SqlSent":false,"original178SourceBytes":103,"original178SourceSHA256":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","derived178Bytes":88,"derived178SHA256":"a8447783d3453a7da429294af5d19816a8df6b63110cb6b51ee98d57283a63f3","original179SourceBytes":1729,"original179SourceSHA256":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","original180SourceBytes":282,"original180SourceSHA256":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","ordinal179SqlSent":true,"ordinal180SqlSent":true,"dormantCallExpiryServiceOnly176Verified":true,"statusHelperExactAclAndStoredBody177Verified":true,"legacyWaitlistPositionServiceOnly178Verified":true,"publicRatingsRoutineExactBody179Verified":true,"legacyNearbyRoutineExactAclAndDefaults180Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets180Verified":true,"samePriorMetadataAndPublicDefaultAcl180Verified":true,"allFiveOrdinalCommitAndFreshReadbackVerified":true,"ordinal181SqlSent":true,"sameRunBaseline180Verified":true,"baseline180LedgerSHA256":"995ad537d24e11fb312ae66f648b2b9d0d071b344feb150e317491977622489a","original181SourceBytes":489,"original181SourceSHA256":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","ordinal182SqlSent":true,"original182SourceBytes":1107,"original182SourceSHA256":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","ordinal183SqlSent":true,"original183SourceBytes":524,"original183SourceSHA256":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","ordinal184SqlSent":true,"original184SourceBytes":450,"original184SourceSHA256":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","ordinal185SqlSent":true,"original185SourceBytes":548,"original185SourceSHA256":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","ordinal186SqlSent":true,"original186SourceBytes":963,"original186SourceSHA256":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","itemMediaMetadataExactPhysicalPublicPolicyAndCurrentItems23Rte181Verified":true,"videoLikeToggleRoutineExactBodyAndAcl182Verified":true,"videoLikesPolicyIdentityTableAclAndUntouchedColumnAcl183Verified":true,"wishlistWildcardRoutineExactBody184Verified":true,"videoViewCounterRoutineExactLanguageBodyAndAcl185Verified":true,"twelveAuthenticatedRpcExactAclsAndRetainedOids186Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets186Verified":true,"samePriorMetadataAndPublicDefaultAcl186Verified":true,"allSixOrdinalCommitAndFreshReadbackVerified":true,"ordinal187SqlSent":false}' >"$r/schema-186-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":187,"baselineObserved":186,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166,169,171,172,174,175,179,180,181,182,183,184,185,186],"appliedAnchoredDerivativeOrdinals":[154,157,167,168,170,173,176,177,178,187],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-item-inventory-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":true,"original168SourceBytes":1349,"original168SourceSHA256":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","original168SqlSent":false,"omitted168WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[26,26],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived168Bytes":1334,"derived168SHA256":"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd","derived168WrapperOnlyVerified":true,"original169SourceBytes":1019,"original169SourceSHA256":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","sameRunBaseline167Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBucketProjectionVerified":true,"coordinateEmptyUpdateSafetyAndNoStatementTriggerOrRuleVerified":true,"coordinateInvokerRoutineAndExactTwoTriggerMetadataVerified":true,"matchCursorIndexesAndInvokerCountsRoutineVerified":true,"publicDefaultAclInvariantVerified":true,"bothCommitAndFreshReadbackVerified":true,"ordinal170SqlSent":true,"original170SourceBytes":2921,"original170SourceSHA256":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","original170SqlSent":false,"omitted170WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[74,74],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived170Bytes":2906,"derived170SHA256":"12764843bcd72423ba6aeb35c3bd85f3e66a6470ad44805a9c457aea0360cd8f","derived170WrapperOnlyVerified":true,"sameRunBaseline169Verified":true,"messageTableUpdateRemovedAndReadAtOnlyScopedUpdateVerified":true,"messageFiveInsertColumnsPreservedVerified":true,"messageMutationGuardBodyOnlyVerified":true,"waitlistRoutineJsonbNewOidAndExactAclVerified":true,"databaseUptimeRoutineServiceOwnerOnlyDormantVerified":true,"samePublicDefaultAclInvariant170Verified":true,"sameFourPhysicalPolicyIdentitiesAndThreePrivateBuckets170Verified":true,"derived170CommitAndFreshReadbackVerified":true,"ordinal171SqlSent":true,"original171SourceBytes":21054,"original171SourceSHA256":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","sameRunBaseline170Verified":true,"inventoryEmptyDmlAndNoApplicableStatementTriggerRuleOrForeignKeyVerified":true,"inventoryExactColumnDefaultsAndConstraintsVerified":true,"inventoryCompositeReservationPrimaryKeyVerified":true,"historicalStoragePolicyItems20RtePreservedAndActualItems23Verified":true,"inventoryExactRoutineAndTriggerMetadataVerified":true,"sameMessageScopedAclAndPublicDefaults171Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets171Verified":true,"original171CommitAndFreshReadbackVerified":true,"ordinal172SqlSent":true,"sameRunBaseline171Verified":true,"baseline171LedgerSHA256":"6645e58479d177c1599fb68839ea41696bd815595f0cbcb337c2de1ce5dc6f51","original172SourceBytes":3146,"original172SourceSHA256":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","original173SqlSent":false,"original173SourceBytes":1142,"original173SourceSHA256":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","derived173Bytes":1127,"derived173SHA256":"9a3f923ec775e74b31de0218456159383b12a11287eb8db88e9a54bcf1256a3e","original174SourceBytes":1414,"original174SourceSHA256":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","original175SourceBytes":995,"original175SourceSHA256":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","ordinal174SqlSent":true,"ordinal175SqlSent":true,"backgroundJobKindExactFiveAndDormantCleanupDefinitions172Verified":true,"imageCleanupRoutineAndExactPhysicalStoragePolicy173Verified":true,"releaseDeletedTradeInventoryTriggerAndEmptyRepair174Verified":true,"videoCleanupRoutineAndExactPhysicalStoragePolicy175Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets175Verified":true,"samePublicDefaultAclAndPriorMetadata175Verified":true,"allFourOrdinalCommitAndFreshReadbackVerified":true,"ordinal176SqlSent":true,"sameRunBaseline175Verified":true,"baseline175LedgerSHA256":"38047cc302c9cf802350da67d915da88f04af12a7be6ec70b08c3bd6dbdfd835","original176SqlSent":false,"original176SourceBytes":175,"original176SourceSHA256":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","derived176Bytes":160,"derived176SHA256":"47951ffa94cf602bd3aaf7f7f664c9d635b244d5c45a2889ddff1c777476e28a","original177SqlSent":false,"original177SourceBytes":499,"original177SourceSHA256":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","derived177Bytes":484,"derived177SHA256":"65fe86b1e0baee673f4472195914460fc172f3bd6ae40086eb3f5f6c8f2c73fe","original178SqlSent":false,"original178SourceBytes":103,"original178SourceSHA256":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","derived178Bytes":88,"derived178SHA256":"a8447783d3453a7da429294af5d19816a8df6b63110cb6b51ee98d57283a63f3","original179SourceBytes":1729,"original179SourceSHA256":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","original180SourceBytes":282,"original180SourceSHA256":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","ordinal179SqlSent":true,"ordinal180SqlSent":true,"dormantCallExpiryServiceOnly176Verified":true,"statusHelperExactAclAndStoredBody177Verified":true,"legacyWaitlistPositionServiceOnly178Verified":true,"publicRatingsRoutineExactBody179Verified":true,"legacyNearbyRoutineExactAclAndDefaults180Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets180Verified":true,"samePriorMetadataAndPublicDefaultAcl180Verified":true,"allFiveOrdinalCommitAndFreshReadbackVerified":true,"ordinal181SqlSent":true,"sameRunBaseline180Verified":true,"baseline180LedgerSHA256":"995ad537d24e11fb312ae66f648b2b9d0d071b344feb150e317491977622489a","original181SourceBytes":489,"original181SourceSHA256":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","ordinal182SqlSent":true,"original182SourceBytes":1107,"original182SourceSHA256":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","ordinal183SqlSent":true,"original183SourceBytes":524,"original183SourceSHA256":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","ordinal184SqlSent":true,"original184SourceBytes":450,"original184SourceSHA256":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","ordinal185SqlSent":true,"original185SourceBytes":548,"original185SourceSHA256":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","ordinal186SqlSent":true,"original186SourceBytes":963,"original186SourceSHA256":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","itemMediaMetadataExactPhysicalPublicPolicyAndCurrentItems23Rte181Verified":true,"videoLikeToggleRoutineExactBodyAndAcl182Verified":true,"videoLikesPolicyIdentityTableAclAndUntouchedColumnAcl183Verified":true,"wishlistWildcardRoutineExactBody184Verified":true,"videoViewCounterRoutineExactLanguageBodyAndAcl185Verified":true,"twelveAuthenticatedRpcExactAclsAndRetainedOids186Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets186Verified":true,"samePriorMetadataAndPublicDefaultAcl186Verified":true,"allSixOrdinalCommitAndFreshReadbackVerified":true,"ordinal187SqlSent":true,"sameRunBaseline186Verified":true,"baseline186LedgerSHA256":"61e05acdb440d65f9c75b40830e987c154b54a68c31796f5d9b644c8b41b72f9","original187SourceSHA256":"a19762e407a34699e6f6c4194312fc6d6a32975d1d80a0060ca78b1187af481c","original187SourceBytes":22615,"original187SqlSent":false,"derived187Bytes":22601,"derived187SHA256":"1b9b11210dadcb4ac4f1a1efa4104dfe86b2089e63ee78019046ae45ff2f28f7","derived187WrapperOnlyVerified":true,"avatarBucketSingleExistingSameValueMetadataUpdate187Verified":true,"avatarBucketExactFkAndTriggerSafety187Verified":true,"globalPhysicalCatalogDirectoryDelta187Verified":true,"exactPriorTenRoutineBodyChangesAndTwoNewRoutines187Verified":true,"exactTableAclAndFourPhysicalPolicyChanges187Verified":true,"samePriorSixAndTwoNewPhysicalAvatarPolicyIdentities187Verified":true,"videoViewersCompositePrimaryKeyForeignKeysAndInternalTriggers187Verified":true,"samePrivateBucketProjection187Verified":true,"derived187CommitAndFreshReadbackVerified":true,"ordinal188SqlSent":false,"post187MessagesFiveAuthenticatedInsertColumnGrantsRevoked":true,"post187MessagesReadAtUpdateGrantRetained":true,"post187MessagesOtherColumnMetadataAndGrantsUnchanged":true,"post187AnonymousAndAuthenticatedInsertDeniedIncludingSetRoles":true}' >"$r/schema-187-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":188,"baselineObserved":187,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166,169,171,172,174,175,179,180,181,182,183,184,185,186],"appliedAnchoredDerivativeOrdinals":[154,157,167,168,170,173,176,177,178,187,188],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-item-inventory-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":true,"original168SourceBytes":1349,"original168SourceSHA256":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","original168SqlSent":false,"omitted168WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[26,26],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived168Bytes":1334,"derived168SHA256":"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd","derived168WrapperOnlyVerified":true,"original169SourceBytes":1019,"original169SourceSHA256":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","sameRunBaseline167Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBucketProjectionVerified":true,"coordinateEmptyUpdateSafetyAndNoStatementTriggerOrRuleVerified":true,"coordinateInvokerRoutineAndExactTwoTriggerMetadataVerified":true,"matchCursorIndexesAndInvokerCountsRoutineVerified":true,"publicDefaultAclInvariantVerified":true,"bothCommitAndFreshReadbackVerified":true,"ordinal170SqlSent":true,"original170SourceBytes":2921,"original170SourceSHA256":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","original170SqlSent":false,"omitted170WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[74,74],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived170Bytes":2906,"derived170SHA256":"12764843bcd72423ba6aeb35c3bd85f3e66a6470ad44805a9c457aea0360cd8f","derived170WrapperOnlyVerified":true,"sameRunBaseline169Verified":true,"messageTableUpdateRemovedAndReadAtOnlyScopedUpdateVerified":true,"messageFiveInsertColumnsPreservedVerified":true,"messageMutationGuardBodyOnlyVerified":true,"waitlistRoutineJsonbNewOidAndExactAclVerified":true,"databaseUptimeRoutineServiceOwnerOnlyDormantVerified":true,"samePublicDefaultAclInvariant170Verified":true,"sameFourPhysicalPolicyIdentitiesAndThreePrivateBuckets170Verified":true,"derived170CommitAndFreshReadbackVerified":true,"ordinal171SqlSent":true,"original171SourceBytes":21054,"original171SourceSHA256":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","sameRunBaseline170Verified":true,"inventoryEmptyDmlAndNoApplicableStatementTriggerRuleOrForeignKeyVerified":true,"inventoryExactColumnDefaultsAndConstraintsVerified":true,"inventoryCompositeReservationPrimaryKeyVerified":true,"historicalStoragePolicyItems20RtePreservedAndActualItems23Verified":true,"inventoryExactRoutineAndTriggerMetadataVerified":true,"sameMessageScopedAclAndPublicDefaults171Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets171Verified":true,"original171CommitAndFreshReadbackVerified":true,"ordinal172SqlSent":true,"sameRunBaseline171Verified":true,"baseline171LedgerSHA256":"6645e58479d177c1599fb68839ea41696bd815595f0cbcb337c2de1ce5dc6f51","original172SourceBytes":3146,"original172SourceSHA256":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","original173SqlSent":false,"original173SourceBytes":1142,"original173SourceSHA256":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","derived173Bytes":1127,"derived173SHA256":"9a3f923ec775e74b31de0218456159383b12a11287eb8db88e9a54bcf1256a3e","original174SourceBytes":1414,"original174SourceSHA256":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","original175SourceBytes":995,"original175SourceSHA256":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","ordinal174SqlSent":true,"ordinal175SqlSent":true,"backgroundJobKindExactFiveAndDormantCleanupDefinitions172Verified":true,"imageCleanupRoutineAndExactPhysicalStoragePolicy173Verified":true,"releaseDeletedTradeInventoryTriggerAndEmptyRepair174Verified":true,"videoCleanupRoutineAndExactPhysicalStoragePolicy175Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets175Verified":true,"samePublicDefaultAclAndPriorMetadata175Verified":true,"allFourOrdinalCommitAndFreshReadbackVerified":true,"ordinal176SqlSent":true,"sameRunBaseline175Verified":true,"baseline175LedgerSHA256":"38047cc302c9cf802350da67d915da88f04af12a7be6ec70b08c3bd6dbdfd835","original176SqlSent":false,"original176SourceBytes":175,"original176SourceSHA256":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","derived176Bytes":160,"derived176SHA256":"47951ffa94cf602bd3aaf7f7f664c9d635b244d5c45a2889ddff1c777476e28a","original177SqlSent":false,"original177SourceBytes":499,"original177SourceSHA256":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","derived177Bytes":484,"derived177SHA256":"65fe86b1e0baee673f4472195914460fc172f3bd6ae40086eb3f5f6c8f2c73fe","original178SqlSent":false,"original178SourceBytes":103,"original178SourceSHA256":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","derived178Bytes":88,"derived178SHA256":"a8447783d3453a7da429294af5d19816a8df6b63110cb6b51ee98d57283a63f3","original179SourceBytes":1729,"original179SourceSHA256":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","original180SourceBytes":282,"original180SourceSHA256":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","ordinal179SqlSent":true,"ordinal180SqlSent":true,"dormantCallExpiryServiceOnly176Verified":true,"statusHelperExactAclAndStoredBody177Verified":true,"legacyWaitlistPositionServiceOnly178Verified":true,"publicRatingsRoutineExactBody179Verified":true,"legacyNearbyRoutineExactAclAndDefaults180Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets180Verified":true,"samePriorMetadataAndPublicDefaultAcl180Verified":true,"allFiveOrdinalCommitAndFreshReadbackVerified":true,"ordinal181SqlSent":true,"sameRunBaseline180Verified":true,"baseline180LedgerSHA256":"995ad537d24e11fb312ae66f648b2b9d0d071b344feb150e317491977622489a","original181SourceBytes":489,"original181SourceSHA256":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","ordinal182SqlSent":true,"original182SourceBytes":1107,"original182SourceSHA256":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","ordinal183SqlSent":true,"original183SourceBytes":524,"original183SourceSHA256":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","ordinal184SqlSent":true,"original184SourceBytes":450,"original184SourceSHA256":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","ordinal185SqlSent":true,"original185SourceBytes":548,"original185SourceSHA256":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","ordinal186SqlSent":true,"original186SourceBytes":963,"original186SourceSHA256":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","itemMediaMetadataExactPhysicalPublicPolicyAndCurrentItems23Rte181Verified":true,"videoLikeToggleRoutineExactBodyAndAcl182Verified":true,"videoLikesPolicyIdentityTableAclAndUntouchedColumnAcl183Verified":true,"wishlistWildcardRoutineExactBody184Verified":true,"videoViewCounterRoutineExactLanguageBodyAndAcl185Verified":true,"twelveAuthenticatedRpcExactAclsAndRetainedOids186Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets186Verified":true,"samePriorMetadataAndPublicDefaultAcl186Verified":true,"allSixOrdinalCommitAndFreshReadbackVerified":true,"ordinal187SqlSent":true,"sameRunBaseline186Verified":true,"baseline186LedgerSHA256":"61e05acdb440d65f9c75b40830e987c154b54a68c31796f5d9b644c8b41b72f9","original187SourceSHA256":"a19762e407a34699e6f6c4194312fc6d6a32975d1d80a0060ca78b1187af481c","original187SourceBytes":22615,"original187SqlSent":false,"derived187Bytes":22601,"derived187SHA256":"1b9b11210dadcb4ac4f1a1efa4104dfe86b2089e63ee78019046ae45ff2f28f7","derived187WrapperOnlyVerified":true,"avatarBucketSingleExistingSameValueMetadataUpdate187Verified":true,"avatarBucketExactFkAndTriggerSafety187Verified":true,"globalPhysicalCatalogDirectoryDelta187Verified":true,"exactPriorTenRoutineBodyChangesAndTwoNewRoutines187Verified":true,"exactTableAclAndFourPhysicalPolicyChanges187Verified":true,"samePriorSixAndTwoNewPhysicalAvatarPolicyIdentities187Verified":true,"videoViewersCompositePrimaryKeyForeignKeysAndInternalTriggers187Verified":true,"samePrivateBucketProjection187Verified":true,"derived187CommitAndFreshReadbackVerified":true,"ordinal188SqlSent":true,"post187MessagesFiveAuthenticatedInsertColumnGrantsRevoked":true,"post187MessagesReadAtUpdateGrantRetained":true,"post187MessagesOtherColumnMetadataAndGrantsUnchanged":true,"post187AnonymousAndAuthenticatedInsertDeniedIncludingSetRoles":true,"sameRunBaseline187Verified":true,"baseline187LedgerSHA256":"1b7a01ff28c0e61d6a8d087014097940c7904d2e5d13a5473bfcf845e3eb5620","original188SourceSHA256":"3961de64e2e9416132373c23cea6acd0cf4c4f17cabafee810125a5e48cd1b69","original188SourceBytes":6204,"original188SqlSent":false,"derived188Bytes":6189,"derived188SHA256":"b86d7b7bd0001c3243a86874aa8d7cca87cf8204c45a62364d19b44ea11d82ee","derived188WrapperOnlyVerified":true,"mediaCleanupSixthJobKindExactCheckAndEmptyJobs188Verified":true,"fourDormantRoutineBodiesMetadataAcls188Verified":true,"sevenExactPhysicalRowTriggersAndAttributeBindings188Verified":true,"allOtherPriorMetadataAndEightPhysicalStoragePolicyBindings188Verified":true,"derived188CommitAndFreshReadbackVerified":true,"ordinal189SqlSent":false}' >"$r/schema-188-anchored-ledger.json" || rc=1
      printf '%s\n' '{"lastVerifiedOrdinal":199,"baselineObserved":188,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166,169,171,172,174,175,179,180,181,182,183,184,185,186,190,192,193,195,196,197,198,199],"appliedAnchoredDerivativeOrdinals":[154,157,167,168,170,173,176,177,178,187,188,189,191,194],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-item-inventory-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":true,"original168SourceBytes":1349,"original168SourceSHA256":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","original168SqlSent":false,"omitted168WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[26,26],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived168Bytes":1334,"derived168SHA256":"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd","derived168WrapperOnlyVerified":true,"original169SourceBytes":1019,"original169SourceSHA256":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","sameRunBaseline167Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBucketProjectionVerified":true,"coordinateEmptyUpdateSafetyAndNoStatementTriggerOrRuleVerified":true,"coordinateInvokerRoutineAndExactTwoTriggerMetadataVerified":true,"matchCursorIndexesAndInvokerCountsRoutineVerified":true,"publicDefaultAclInvariantVerified":true,"bothCommitAndFreshReadbackVerified":true,"ordinal170SqlSent":true,"original170SourceBytes":2921,"original170SourceSHA256":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","original170SqlSent":false,"omitted170WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[74,74],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived170Bytes":2906,"derived170SHA256":"12764843bcd72423ba6aeb35c3bd85f3e66a6470ad44805a9c457aea0360cd8f","derived170WrapperOnlyVerified":true,"sameRunBaseline169Verified":true,"messageTableUpdateRemovedAndReadAtOnlyScopedUpdateVerified":true,"messageFiveInsertColumnsPreservedVerified":true,"messageMutationGuardBodyOnlyVerified":true,"waitlistRoutineJsonbNewOidAndExactAclVerified":true,"databaseUptimeRoutineServiceOwnerOnlyDormantVerified":true,"samePublicDefaultAclInvariant170Verified":true,"sameFourPhysicalPolicyIdentitiesAndThreePrivateBuckets170Verified":true,"derived170CommitAndFreshReadbackVerified":true,"ordinal171SqlSent":true,"original171SourceBytes":21054,"original171SourceSHA256":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","sameRunBaseline170Verified":true,"inventoryEmptyDmlAndNoApplicableStatementTriggerRuleOrForeignKeyVerified":true,"inventoryExactColumnDefaultsAndConstraintsVerified":true,"inventoryCompositeReservationPrimaryKeyVerified":true,"historicalStoragePolicyItems20RtePreservedAndActualItems23Verified":true,"inventoryExactRoutineAndTriggerMetadataVerified":true,"sameMessageScopedAclAndPublicDefaults171Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets171Verified":true,"original171CommitAndFreshReadbackVerified":true,"ordinal172SqlSent":true,"sameRunBaseline171Verified":true,"baseline171LedgerSHA256":"6645e58479d177c1599fb68839ea41696bd815595f0cbcb337c2de1ce5dc6f51","original172SourceBytes":3146,"original172SourceSHA256":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","original173SqlSent":false,"original173SourceBytes":1142,"original173SourceSHA256":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","derived173Bytes":1127,"derived173SHA256":"9a3f923ec775e74b31de0218456159383b12a11287eb8db88e9a54bcf1256a3e","original174SourceBytes":1414,"original174SourceSHA256":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","original175SourceBytes":995,"original175SourceSHA256":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","ordinal174SqlSent":true,"ordinal175SqlSent":true,"backgroundJobKindExactFiveAndDormantCleanupDefinitions172Verified":true,"imageCleanupRoutineAndExactPhysicalStoragePolicy173Verified":true,"releaseDeletedTradeInventoryTriggerAndEmptyRepair174Verified":true,"videoCleanupRoutineAndExactPhysicalStoragePolicy175Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets175Verified":true,"samePublicDefaultAclAndPriorMetadata175Verified":true,"allFourOrdinalCommitAndFreshReadbackVerified":true,"ordinal176SqlSent":true,"sameRunBaseline175Verified":true,"baseline175LedgerSHA256":"38047cc302c9cf802350da67d915da88f04af12a7be6ec70b08c3bd6dbdfd835","original176SqlSent":false,"original176SourceBytes":175,"original176SourceSHA256":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","derived176Bytes":160,"derived176SHA256":"47951ffa94cf602bd3aaf7f7f664c9d635b244d5c45a2889ddff1c777476e28a","original177SqlSent":false,"original177SourceBytes":499,"original177SourceSHA256":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","derived177Bytes":484,"derived177SHA256":"65fe86b1e0baee673f4472195914460fc172f3bd6ae40086eb3f5f6c8f2c73fe","original178SqlSent":false,"original178SourceBytes":103,"original178SourceSHA256":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","derived178Bytes":88,"derived178SHA256":"a8447783d3453a7da429294af5d19816a8df6b63110cb6b51ee98d57283a63f3","original179SourceBytes":1729,"original179SourceSHA256":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","original180SourceBytes":282,"original180SourceSHA256":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","ordinal179SqlSent":true,"ordinal180SqlSent":true,"dormantCallExpiryServiceOnly176Verified":true,"statusHelperExactAclAndStoredBody177Verified":true,"legacyWaitlistPositionServiceOnly178Verified":true,"publicRatingsRoutineExactBody179Verified":true,"legacyNearbyRoutineExactAclAndDefaults180Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets180Verified":true,"samePriorMetadataAndPublicDefaultAcl180Verified":true,"allFiveOrdinalCommitAndFreshReadbackVerified":true,"ordinal181SqlSent":true,"sameRunBaseline180Verified":true,"baseline180LedgerSHA256":"995ad537d24e11fb312ae66f648b2b9d0d071b344feb150e317491977622489a","original181SourceBytes":489,"original181SourceSHA256":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","ordinal182SqlSent":true,"original182SourceBytes":1107,"original182SourceSHA256":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","ordinal183SqlSent":true,"original183SourceBytes":524,"original183SourceSHA256":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","ordinal184SqlSent":true,"original184SourceBytes":450,"original184SourceSHA256":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","ordinal185SqlSent":true,"original185SourceBytes":548,"original185SourceSHA256":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","ordinal186SqlSent":true,"original186SourceBytes":963,"original186SourceSHA256":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","itemMediaMetadataExactPhysicalPublicPolicyAndCurrentItems23Rte181Verified":true,"videoLikeToggleRoutineExactBodyAndAcl182Verified":true,"videoLikesPolicyIdentityTableAclAndUntouchedColumnAcl183Verified":true,"wishlistWildcardRoutineExactBody184Verified":true,"videoViewCounterRoutineExactLanguageBodyAndAcl185Verified":true,"twelveAuthenticatedRpcExactAclsAndRetainedOids186Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets186Verified":true,"samePriorMetadataAndPublicDefaultAcl186Verified":true,"allSixOrdinalCommitAndFreshReadbackVerified":true,"ordinal187SqlSent":true,"sameRunBaseline186Verified":true,"baseline186LedgerSHA256":"61e05acdb440d65f9c75b40830e987c154b54a68c31796f5d9b644c8b41b72f9","original187SourceSHA256":"a19762e407a34699e6f6c4194312fc6d6a32975d1d80a0060ca78b1187af481c","original187SourceBytes":22615,"original187SqlSent":false,"derived187Bytes":22601,"derived187SHA256":"1b9b11210dadcb4ac4f1a1efa4104dfe86b2089e63ee78019046ae45ff2f28f7","derived187WrapperOnlyVerified":true,"avatarBucketSingleExistingSameValueMetadataUpdate187Verified":true,"avatarBucketExactFkAndTriggerSafety187Verified":true,"globalPhysicalCatalogDirectoryDelta187Verified":true,"exactPriorTenRoutineBodyChangesAndTwoNewRoutines187Verified":true,"exactTableAclAndFourPhysicalPolicyChanges187Verified":true,"samePriorSixAndTwoNewPhysicalAvatarPolicyIdentities187Verified":true,"videoViewersCompositePrimaryKeyForeignKeysAndInternalTriggers187Verified":true,"samePrivateBucketProjection187Verified":true,"derived187CommitAndFreshReadbackVerified":true,"ordinal188SqlSent":true,"post187MessagesFiveAuthenticatedInsertColumnGrantsRevoked":true,"post187MessagesReadAtUpdateGrantRetained":true,"post187MessagesOtherColumnMetadataAndGrantsUnchanged":true,"post187AnonymousAndAuthenticatedInsertDeniedIncludingSetRoles":true,"sameRunBaseline187Verified":true,"baseline187LedgerSHA256":"1b7a01ff28c0e61d6a8d087014097940c7904d2e5d13a5473bfcf845e3eb5620","original188SourceSHA256":"3961de64e2e9416132373c23cea6acd0cf4c4f17cabafee810125a5e48cd1b69","original188SourceBytes":6204,"original188SqlSent":false,"derived188Bytes":6189,"derived188SHA256":"b86d7b7bd0001c3243a86874aa8d7cca87cf8204c45a62364d19b44ea11d82ee","derived188WrapperOnlyVerified":true,"mediaCleanupSixthJobKindExactCheckAndEmptyJobs188Verified":true,"fourDormantRoutineBodiesMetadataAcls188Verified":true,"sevenExactPhysicalRowTriggersAndAttributeBindings188Verified":true,"allOtherPriorMetadataAndEightPhysicalStoragePolicyBindings188Verified":true,"derived188CommitAndFreshReadbackVerified":true,"ordinal189SqlSent":true,"baseline188LedgerSHA256":"831fa937498eea7280032c780b0f6540d1018f5652e520a3e5ac25817c11ba23","sameRunCompleteBaseline188Verified":true,"original189SourceBytes":6871,"original189SourceSHA256":"2757bcdb360a18b117de76e0e53c919b5d93331c5041f7800136fce6035e648a","original189SqlSent":false,"derived189Bytes":6857,"derived189SHA256":"c13e077d3082fd8530b5aa29ebd6c01b929adf109d31a54a73666234591cc47f","derived189WrapperOnlyVerified":true,"ordinal189CommitAndFreshReadbackVerified":true,"ordinal190SqlSent":true,"original190SourceBytes":431,"original190SourceSHA256":"46b68650f814a38e9563f9bd7f49c098d69b428bb29a8a69e93c19d7a638947b","ordinal190CommitAndFreshReadbackVerified":true,"ordinal191SqlSent":true,"original191SourceBytes":5585,"original191SourceSHA256":"cb1d7d5ba48fbe085f699d7aa87d9ce8ce4a4aa03b8b704e5c9eeafca96e7684","original191SqlSent":false,"derived191Bytes":5570,"derived191SHA256":"83ca5d4a5f541164b95d6765102a3abd5a8fdcb742ba5a66a44cf41bedf97a05","derived191WrapperOnlyVerified":true,"ordinal191CommitAndFreshReadbackVerified":true,"ordinal192SqlSent":true,"original192SourceBytes":1080,"original192SourceSHA256":"7d773ac97855d8934c56aa7c8737805c0827b75feacdf187df58a5b90c7ad3b9","ordinal192CommitAndFreshReadbackVerified":true,"ordinal193SqlSent":true,"original193SourceBytes":153,"original193SourceSHA256":"19a243846372ab7c5d159f1c6135e18dfdd8d3464f77eb56ef7808e71cc83645","ordinal193CommitAndFreshReadbackVerified":true,"ordinal194SqlSent":true,"original194SourceBytes":5957,"original194SourceSHA256":"3263cafa35a0327c957ab8397c3ac23ac19d958f1551671e3bf65d98ece227b1","original194SqlSent":false,"derived194Bytes":5943,"derived194SHA256":"a77b9581de08511fd26883c23323640e8367c9db3d4ac14834aa963240615145","derived194WrapperOnlyVerified":true,"ordinal194CommitAndFreshReadbackVerified":true,"ordinal195SqlSent":true,"original195SourceBytes":1605,"original195SourceSHA256":"59ce0fe1611de838a3ce38a46be64d83d9b3a39f9a0b9fdc40033bf08c88422e","ordinal195CommitAndFreshReadbackVerified":true,"ordinal196SqlSent":true,"original196SourceBytes":1756,"original196SourceSHA256":"c7cd1a361072a17f0ec76e25b4ea522d162e1b57f96c620c906c04f38f8024d8","ordinal196CommitAndFreshReadbackVerified":true,"ordinal197SqlSent":true,"original197SourceBytes":967,"original197SourceSHA256":"3db566b7f4a8d832671f9f577b732b7f004f88e059acd58cc633cc0bcc46b09f","ordinal197CommitAndFreshReadbackVerified":true,"ordinal198SqlSent":true,"original198SourceBytes":698,"original198SourceSHA256":"def3bd5903ffc249f7c68ac1da54676b74cfad50d4a8752adaff34381b191dd9","ordinal198CommitAndFreshReadbackVerified":true,"ordinal199SqlSent":true,"original199SourceBytes":1086,"original199SourceSHA256":"915dc5e9bd40efcf8f4fb6f21769e4563572464255452d93ca446e10145b9ce1","ordinal199CommitAndFreshReadbackVerified":true,"allElevenPerOrdinalPhysicalCatalogAclAndDependencyTransitionsVerified":true,"allElevenFreshReadOnlySessionsVerified":true,"allEightBoundStoragePolicyIdentitiesAndBucketProjection199Verified":true,"privateSignupTableEmptyAndExactAclVerified":true,"signupLimitsDefaultAclAndRoleDenialsVerified":true,"exactRawProfileViewBeforeAndAfter189AndBarrier199Verified":true,"blockedItemsPolicyRawAstAndDeparseVerified":true,"physicalMediaGuards192AndDefiner193Verified":true,"rawProfileDirectorySelectDenied199Verified":true,"zeroAppRowsAndNoClientsBeforeOrBetween189Through199Verified":true,"ordinal200SqlSent":false}' >"$r/schema-199-anchored-ledger.json" || rc=1
      [[ "$(sha256sum -- "$r/j78-fixed-trace" | cut -d' ' -f1)" = 019ce648d06377349ef43dac01d29a62808c32ccafaccf5e5718ae2f7d881b47 && "$(wc -c < "$r/j78-fixed-trace")" -eq 4421 && "$(sha256sum -- "$r/schema-199-anchored-ledger.json" | cut -d' ' -f1)" = 63823ebd9e27e9f07a253b3dfbb9598dad15275cb3157c4c3fdf20a371c5bd01 ]] || rc=1
      if [[ $rc = 0 ]]; then printf '%s\n' '{"lastVerifiedOrdinal":201,"baselineObserved":199,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166,169,171,172,174,175,179,180,181,182,183,184,185,186,190,192,193,195,196,197,198,199],"appliedAnchoredDerivativeOrdinals":[154,157,167,168,170,173,176,177,178,187,188,189,191,194,200,201],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-item-inventory-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":true,"original168SourceBytes":1349,"original168SourceSHA256":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","original168SqlSent":false,"omitted168WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[26,26],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived168Bytes":1334,"derived168SHA256":"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd","derived168WrapperOnlyVerified":true,"original169SourceBytes":1019,"original169SourceSHA256":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","sameRunBaseline167Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBucketProjectionVerified":true,"coordinateEmptyUpdateSafetyAndNoStatementTriggerOrRuleVerified":true,"coordinateInvokerRoutineAndExactTwoTriggerMetadataVerified":true,"matchCursorIndexesAndInvokerCountsRoutineVerified":true,"publicDefaultAclInvariantVerified":true,"bothCommitAndFreshReadbackVerified":true,"ordinal170SqlSent":true,"original170SourceBytes":2921,"original170SourceSHA256":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","original170SqlSent":false,"omitted170WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[74,74],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived170Bytes":2906,"derived170SHA256":"12764843bcd72423ba6aeb35c3bd85f3e66a6470ad44805a9c457aea0360cd8f","derived170WrapperOnlyVerified":true,"sameRunBaseline169Verified":true,"messageTableUpdateRemovedAndReadAtOnlyScopedUpdateVerified":true,"messageFiveInsertColumnsPreservedVerified":true,"messageMutationGuardBodyOnlyVerified":true,"waitlistRoutineJsonbNewOidAndExactAclVerified":true,"databaseUptimeRoutineServiceOwnerOnlyDormantVerified":true,"samePublicDefaultAclInvariant170Verified":true,"sameFourPhysicalPolicyIdentitiesAndThreePrivateBuckets170Verified":true,"derived170CommitAndFreshReadbackVerified":true,"ordinal171SqlSent":true,"original171SourceBytes":21054,"original171SourceSHA256":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","sameRunBaseline170Verified":true,"inventoryEmptyDmlAndNoApplicableStatementTriggerRuleOrForeignKeyVerified":true,"inventoryExactColumnDefaultsAndConstraintsVerified":true,"inventoryCompositeReservationPrimaryKeyVerified":true,"historicalStoragePolicyItems20RtePreservedAndActualItems23Verified":true,"inventoryExactRoutineAndTriggerMetadataVerified":true,"sameMessageScopedAclAndPublicDefaults171Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets171Verified":true,"original171CommitAndFreshReadbackVerified":true,"ordinal172SqlSent":true,"sameRunBaseline171Verified":true,"baseline171LedgerSHA256":"6645e58479d177c1599fb68839ea41696bd815595f0cbcb337c2de1ce5dc6f51","original172SourceBytes":3146,"original172SourceSHA256":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","original173SqlSent":false,"original173SourceBytes":1142,"original173SourceSHA256":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","derived173Bytes":1127,"derived173SHA256":"9a3f923ec775e74b31de0218456159383b12a11287eb8db88e9a54bcf1256a3e","original174SourceBytes":1414,"original174SourceSHA256":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","original175SourceBytes":995,"original175SourceSHA256":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","ordinal174SqlSent":true,"ordinal175SqlSent":true,"backgroundJobKindExactFiveAndDormantCleanupDefinitions172Verified":true,"imageCleanupRoutineAndExactPhysicalStoragePolicy173Verified":true,"releaseDeletedTradeInventoryTriggerAndEmptyRepair174Verified":true,"videoCleanupRoutineAndExactPhysicalStoragePolicy175Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets175Verified":true,"samePublicDefaultAclAndPriorMetadata175Verified":true,"allFourOrdinalCommitAndFreshReadbackVerified":true,"ordinal176SqlSent":true,"sameRunBaseline175Verified":true,"baseline175LedgerSHA256":"38047cc302c9cf802350da67d915da88f04af12a7be6ec70b08c3bd6dbdfd835","original176SqlSent":false,"original176SourceBytes":175,"original176SourceSHA256":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","derived176Bytes":160,"derived176SHA256":"47951ffa94cf602bd3aaf7f7f664c9d635b244d5c45a2889ddff1c777476e28a","original177SqlSent":false,"original177SourceBytes":499,"original177SourceSHA256":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","derived177Bytes":484,"derived177SHA256":"65fe86b1e0baee673f4472195914460fc172f3bd6ae40086eb3f5f6c8f2c73fe","original178SqlSent":false,"original178SourceBytes":103,"original178SourceSHA256":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","derived178Bytes":88,"derived178SHA256":"a8447783d3453a7da429294af5d19816a8df6b63110cb6b51ee98d57283a63f3","original179SourceBytes":1729,"original179SourceSHA256":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","original180SourceBytes":282,"original180SourceSHA256":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","ordinal179SqlSent":true,"ordinal180SqlSent":true,"dormantCallExpiryServiceOnly176Verified":true,"statusHelperExactAclAndStoredBody177Verified":true,"legacyWaitlistPositionServiceOnly178Verified":true,"publicRatingsRoutineExactBody179Verified":true,"legacyNearbyRoutineExactAclAndDefaults180Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets180Verified":true,"samePriorMetadataAndPublicDefaultAcl180Verified":true,"allFiveOrdinalCommitAndFreshReadbackVerified":true,"ordinal181SqlSent":true,"sameRunBaseline180Verified":true,"baseline180LedgerSHA256":"995ad537d24e11fb312ae66f648b2b9d0d071b344feb150e317491977622489a","original181SourceBytes":489,"original181SourceSHA256":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","ordinal182SqlSent":true,"original182SourceBytes":1107,"original182SourceSHA256":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","ordinal183SqlSent":true,"original183SourceBytes":524,"original183SourceSHA256":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","ordinal184SqlSent":true,"original184SourceBytes":450,"original184SourceSHA256":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","ordinal185SqlSent":true,"original185SourceBytes":548,"original185SourceSHA256":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","ordinal186SqlSent":true,"original186SourceBytes":963,"original186SourceSHA256":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","itemMediaMetadataExactPhysicalPublicPolicyAndCurrentItems23Rte181Verified":true,"videoLikeToggleRoutineExactBodyAndAcl182Verified":true,"videoLikesPolicyIdentityTableAclAndUntouchedColumnAcl183Verified":true,"wishlistWildcardRoutineExactBody184Verified":true,"videoViewCounterRoutineExactLanguageBodyAndAcl185Verified":true,"twelveAuthenticatedRpcExactAclsAndRetainedOids186Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets186Verified":true,"samePriorMetadataAndPublicDefaultAcl186Verified":true,"allSixOrdinalCommitAndFreshReadbackVerified":true,"ordinal187SqlSent":true,"sameRunBaseline186Verified":true,"baseline186LedgerSHA256":"61e05acdb440d65f9c75b40830e987c154b54a68c31796f5d9b644c8b41b72f9","original187SourceSHA256":"a19762e407a34699e6f6c4194312fc6d6a32975d1d80a0060ca78b1187af481c","original187SourceBytes":22615,"original187SqlSent":false,"derived187Bytes":22601,"derived187SHA256":"1b9b11210dadcb4ac4f1a1efa4104dfe86b2089e63ee78019046ae45ff2f28f7","derived187WrapperOnlyVerified":true,"avatarBucketSingleExistingSameValueMetadataUpdate187Verified":true,"avatarBucketExactFkAndTriggerSafety187Verified":true,"globalPhysicalCatalogDirectoryDelta187Verified":true,"exactPriorTenRoutineBodyChangesAndTwoNewRoutines187Verified":true,"exactTableAclAndFourPhysicalPolicyChanges187Verified":true,"samePriorSixAndTwoNewPhysicalAvatarPolicyIdentities187Verified":true,"videoViewersCompositePrimaryKeyForeignKeysAndInternalTriggers187Verified":true,"samePrivateBucketProjection187Verified":true,"derived187CommitAndFreshReadbackVerified":true,"ordinal188SqlSent":true,"post187MessagesFiveAuthenticatedInsertColumnGrantsRevoked":true,"post187MessagesReadAtUpdateGrantRetained":true,"post187MessagesOtherColumnMetadataAndGrantsUnchanged":true,"post187AnonymousAndAuthenticatedInsertDeniedIncludingSetRoles":true,"sameRunBaseline187Verified":true,"baseline187LedgerSHA256":"1b7a01ff28c0e61d6a8d087014097940c7904d2e5d13a5473bfcf845e3eb5620","original188SourceSHA256":"3961de64e2e9416132373c23cea6acd0cf4c4f17cabafee810125a5e48cd1b69","original188SourceBytes":6204,"original188SqlSent":false,"derived188Bytes":6189,"derived188SHA256":"b86d7b7bd0001c3243a86874aa8d7cca87cf8204c45a62364d19b44ea11d82ee","derived188WrapperOnlyVerified":true,"mediaCleanupSixthJobKindExactCheckAndEmptyJobs188Verified":true,"fourDormantRoutineBodiesMetadataAcls188Verified":true,"sevenExactPhysicalRowTriggersAndAttributeBindings188Verified":true,"allOtherPriorMetadataAndEightPhysicalStoragePolicyBindings188Verified":true,"derived188CommitAndFreshReadbackVerified":true,"ordinal189SqlSent":true,"baseline188LedgerSHA256":"831fa937498eea7280032c780b0f6540d1018f5652e520a3e5ac25817c11ba23","sameRunCompleteBaseline188Verified":true,"original189SourceBytes":6871,"original189SourceSHA256":"2757bcdb360a18b117de76e0e53c919b5d93331c5041f7800136fce6035e648a","original189SqlSent":false,"derived189Bytes":6857,"derived189SHA256":"c13e077d3082fd8530b5aa29ebd6c01b929adf109d31a54a73666234591cc47f","derived189WrapperOnlyVerified":true,"ordinal189CommitAndFreshReadbackVerified":true,"ordinal190SqlSent":true,"original190SourceBytes":431,"original190SourceSHA256":"46b68650f814a38e9563f9bd7f49c098d69b428bb29a8a69e93c19d7a638947b","ordinal190CommitAndFreshReadbackVerified":true,"ordinal191SqlSent":true,"original191SourceBytes":5585,"original191SourceSHA256":"cb1d7d5ba48fbe085f699d7aa87d9ce8ce4a4aa03b8b704e5c9eeafca96e7684","original191SqlSent":false,"derived191Bytes":5570,"derived191SHA256":"83ca5d4a5f541164b95d6765102a3abd5a8fdcb742ba5a66a44cf41bedf97a05","derived191WrapperOnlyVerified":true,"ordinal191CommitAndFreshReadbackVerified":true,"ordinal192SqlSent":true,"original192SourceBytes":1080,"original192SourceSHA256":"7d773ac97855d8934c56aa7c8737805c0827b75feacdf187df58a5b90c7ad3b9","ordinal192CommitAndFreshReadbackVerified":true,"ordinal193SqlSent":true,"original193SourceBytes":153,"original193SourceSHA256":"19a243846372ab7c5d159f1c6135e18dfdd8d3464f77eb56ef7808e71cc83645","ordinal193CommitAndFreshReadbackVerified":true,"ordinal194SqlSent":true,"original194SourceBytes":5957,"original194SourceSHA256":"3263cafa35a0327c957ab8397c3ac23ac19d958f1551671e3bf65d98ece227b1","original194SqlSent":false,"derived194Bytes":5943,"derived194SHA256":"a77b9581de08511fd26883c23323640e8367c9db3d4ac14834aa963240615145","derived194WrapperOnlyVerified":true,"ordinal194CommitAndFreshReadbackVerified":true,"ordinal195SqlSent":true,"original195SourceBytes":1605,"original195SourceSHA256":"59ce0fe1611de838a3ce38a46be64d83d9b3a39f9a0b9fdc40033bf08c88422e","ordinal195CommitAndFreshReadbackVerified":true,"ordinal196SqlSent":true,"original196SourceBytes":1756,"original196SourceSHA256":"c7cd1a361072a17f0ec76e25b4ea522d162e1b57f96c620c906c04f38f8024d8","ordinal196CommitAndFreshReadbackVerified":true,"ordinal197SqlSent":true,"original197SourceBytes":967,"original197SourceSHA256":"3db566b7f4a8d832671f9f577b732b7f004f88e059acd58cc633cc0bcc46b09f","ordinal197CommitAndFreshReadbackVerified":true,"ordinal198SqlSent":true,"original198SourceBytes":698,"original198SourceSHA256":"def3bd5903ffc249f7c68ac1da54676b74cfad50d4a8752adaff34381b191dd9","ordinal198CommitAndFreshReadbackVerified":true,"ordinal199SqlSent":true,"original199SourceBytes":1086,"original199SourceSHA256":"915dc5e9bd40efcf8f4fb6f21769e4563572464255452d93ca446e10145b9ce1","ordinal199CommitAndFreshReadbackVerified":true,"allElevenPerOrdinalPhysicalCatalogAclAndDependencyTransitionsVerified":true,"allElevenFreshReadOnlySessionsVerified":true,"allEightBoundStoragePolicyIdentitiesAndBucketProjection199Verified":true,"privateSignupTableEmptyAndExactAclVerified":true,"signupLimitsDefaultAclAndRoleDenialsVerified":true,"exactRawProfileViewBeforeAndAfter189AndBarrier199Verified":true,"blockedItemsPolicyRawAstAndDeparseVerified":true,"physicalMediaGuards192AndDefiner193Verified":true,"rawProfileDirectorySelectDenied199Verified":true,"zeroAppRowsAndNoClientsBeforeOrBetween189Through199Verified":true,"ordinal200SqlSent":true,"ordinal201SqlSent":true,"ordinal202SqlSent":false,"raw199EvidenceCommit":"64e1ed537cee845e24bc82897717f209758b3bb1","raw199EvidenceNode":"53199174659/164742081269/18425524951","raw199EvidenceZipSHA256":"1cefeeaf9782ffc274165aaf23519a2b815a4ae12512d4625c3e4d9e37c7d7f0","raw199EvidenceLedgerSHA256":"63823ebd9e27e9f07a253b3dfbb9598dad15275cb3157c4c3fdf20a371c5bd01","sameRunTypedAndFresh199BridgeVerified":true,"sameRunBounded200And201SourceAdmissionVerified":true,"exactMessageIdempotencyIndexAndFunction200Verified":true,"exactMediaReferenceAvatarPredicate201Verified":true,"zeroAppRowsAndNoClientsBeforeOrBetween200And201Verified":true,"original200SourceSHA256":"306b94715e90dca531f2234ec49cb9d6194fd9a14ffa1d108b36f4a6053d0f05","original200SourceBytes":3630,"original200SqlSent":false,"derived200Bytes":3615,"derived200SHA256":"1245620d039ab8f27ee625532e38ab5664382347ddb901e12dec9bf2b8377ace","ordinal200CommitAndFreshReadbackVerified":true,"original201SourceSHA256":"64675701b777239f407b7cad5b48b7aa43f059d5850d7a47eadc509350f48954","original201SourceBytes":858,"original201SqlSent":false,"derived201Bytes":843,"derived201SHA256":"b7a8fde093d7926a8e85b996a2c812be1f25ce9427749835740ac7e39f937198","ordinal201CommitAndFreshReadbackVerified":true}' >"$r/schema-201-anchored-ledger.json" || rc=1; fi
      [[ "$(sha256sum -- "$r/j79-fixed-trace" | cut -d' ' -f1)" = d65811981481d83874888d2c53352e588b4426c6508d5229cfc953026ebc684f && "$(wc -c < "$r/j79-fixed-trace")" -eq 11831 && "$(sha256sum -- "$r/schema-201-anchored-ledger.json" | cut -d' ' -f1)" = 838766d0712bba28e552a8d4cdff43df6a55edb386ed196a5e17eb72064b0eee ]] || rc=1
      if [[ $rc = 0 ]]; then printf '%s\n' '{"lastVerifiedOrdinal":205,"baselineObserved":201,"appliedOriginalOrdinals":[153,155,156,158,159,160,161,162,163,164,165,166,169,171,172,174,175,179,180,181,182,183,184,185,186,190,192,193,195,196,197,198,199],"appliedAnchoredDerivativeOrdinals":[154,157,167,168,170,173,176,177,178,187,188,189,191,194,200,201,202,203,204,205],"omittedOrdinals":[152],"omitted152SourceSHA256":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","omitted152SqlSent":false,"omissionMetadataInvariant":true,"prior112InertDerivativeVerified":true,"prior112StoredBodySHA256":"77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87","original154SourceSHA256":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","original154SourceBytes":2083,"original154SqlSent":false,"omitted154Spans":[{"lines":[17,19],"bytes":34,"sha256":"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"},{"lines":[27,50],"bytes":661,"sha256":"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"}],"derived154Bytes":1388,"derived154SHA256":"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958","derived154StoredBodySHA256":"fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f","original155SourceSHA256":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","original155StoredBodySHA256":"04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","catalogDeltaVerified":true,"roleGraphAndEventHookMetadataInvariant":true,"clientEffectiveAndSetRolePrivilegesDenied":true,"grantOptionsVerified":true,"appRoutineInvoked":false,"dispatcherPresent":false,"pgCronInstalled":false,"pgNetInstalled":false,"workerSchedulerAvailable":false,"vaultEmpty":true,"mailEmpty":true,"rowsEmpty":true,"disposable":true,"scope":"schema-only-local-extension-anchored-derivatives-sterile-item-inventory-metadata","productionEquivalent":false,"cleanupVerified":true,"providerActions":false,"clientFlowsTested":false,"original156SourceSHA256":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","pgTrgmVersion":"1.6","pgTrgmInstalledFromPinnedLocalImage":true,"pgTrgmExactControlAndSQLHashesVerified":true,"pgTrgmModuleDigestSameRun":true,"pgTrgmExactExtensionMembersVerified":true,"pgTrgmOpclassAndSupportVerified":true,"pgTrgmHookGuardsAndACLVerified":true,"noExternalSensitiveExtensionInstalled":true,"original157SourceSHA256":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","original157SourceBytes":3139,"original157SqlSent":false,"omitted157Span":{"lines":[6,6],"bytes":124,"sha256":"42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e"},"derived157Bytes":3015,"derived157SHA256":"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf","derived157StoredBodySHA256":"4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15","runtimeSettingsEmpty":true,"hostedOriginSeedSent":false,"explicitAppRoutinesInvoked":false,"localExtensionAndIndexSupportOnly":true,"platformAutomaticLocalNotifyAndGuardedExtensionHooksOnly":true,"original158SourceSHA256":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","original159SourceSHA256":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","original160SourceSHA256":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","exactOriginal158Through160Verified":true,"sameRunBaseline157Verified":true,"exactStorageRestrictivePoliciesVerified":true,"storageStockPhysicalPairProjectionVerified":true,"storagePolicyDelegationVerified":true,"staffRoleRoutineMetadataVerified":true,"feedCursorIndexesAndRecommendationMetadataVerified":true,"boundedDormantWorkerMetadataVerified":true,"allThreeCommitAndFreshReadbackVerified":true,"original161SourceSHA256":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","original162SourceSHA256":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","original163SourceSHA256":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","original164SourceSHA256":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","original165SourceSHA256":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","exactOriginal161Through165Verified":true,"sameRunBaseline160Verified":true,"legacyChatPublicPoliciesRetired":true,"chatMediaBucketPrivate":true,"storageBucketOnlyApprovedChangeVerified":true,"sameStorageRestrictivePairAndStockProjectionVerified":true,"staffStatementPolicyMetadataVerified":true,"profileWishlistRoutineAndIndexMetadataVerified":true,"adaptiveFeedCoordinateTradeReservationMetadataVerified":true,"emptyReservationBackfillVerified":true,"productEventConstraintVerified":true,"allFiveCommitAndFreshReadbackVerified":true,"original166SourceSHA256":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","original166StoredBodySHA256":"e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","original166ExactBodyOnlyVerified":true,"sameRunBaseline165Verified":true,"sameStorageRestrictivePairBucketAndStockProjectionVerified":true,"original166CommitAndFreshReadbackVerified":true,"ordinal167SqlSent":true,"original167SourceBytes":6585,"original167SourceSHA256":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","original167SqlSent":false,"omitted167WrapperSpans":[{"lines":[2,2],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[102,102],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived167Bytes":6570,"derived167SHA256":"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3","derived167WrapperOnlyVerified":true,"sameRunBaseline166Verified":true,"sameStoragePriorPairAndNewMediaPairPhysicalProjectionVerified":true,"itemMediaBucketsPrivateOnlyApprovedChangeVerified":true,"legacyItemMediaPublicPoliciesRetired":true,"exactItemMediaPolicyMetadataAndRawAstVerified":true,"itemMediaTriggersRestoredAndZeroRowsVerified":true,"itemMediaValidatorBodyOnlyAndServiceOnlyDormantRoutinesVerified":true,"derived167CommitAndFreshReadbackVerified":true,"ordinal168SqlSent":true,"original168SourceBytes":1349,"original168SourceSHA256":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","original168SqlSent":false,"omitted168WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[26,26],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived168Bytes":1334,"derived168SHA256":"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd","derived168WrapperOnlyVerified":true,"original169SourceBytes":1019,"original169SourceSHA256":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","sameRunBaseline167Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBucketProjectionVerified":true,"coordinateEmptyUpdateSafetyAndNoStatementTriggerOrRuleVerified":true,"coordinateInvokerRoutineAndExactTwoTriggerMetadataVerified":true,"matchCursorIndexesAndInvokerCountsRoutineVerified":true,"publicDefaultAclInvariantVerified":true,"bothCommitAndFreshReadbackVerified":true,"ordinal170SqlSent":true,"original170SourceBytes":2921,"original170SourceSHA256":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","original170SqlSent":false,"omitted170WrapperSpans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[74,74],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"derived170Bytes":2906,"derived170SHA256":"12764843bcd72423ba6aeb35c3bd85f3e66a6470ad44805a9c457aea0360cd8f","derived170WrapperOnlyVerified":true,"sameRunBaseline169Verified":true,"messageTableUpdateRemovedAndReadAtOnlyScopedUpdateVerified":true,"messageFiveInsertColumnsPreservedVerified":true,"messageMutationGuardBodyOnlyVerified":true,"waitlistRoutineJsonbNewOidAndExactAclVerified":true,"databaseUptimeRoutineServiceOwnerOnlyDormantVerified":true,"samePublicDefaultAclInvariant170Verified":true,"sameFourPhysicalPolicyIdentitiesAndThreePrivateBuckets170Verified":true,"derived170CommitAndFreshReadbackVerified":true,"ordinal171SqlSent":true,"original171SourceBytes":21054,"original171SourceSHA256":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","sameRunBaseline170Verified":true,"inventoryEmptyDmlAndNoApplicableStatementTriggerRuleOrForeignKeyVerified":true,"inventoryExactColumnDefaultsAndConstraintsVerified":true,"inventoryCompositeReservationPrimaryKeyVerified":true,"historicalStoragePolicyItems20RtePreservedAndActualItems23Verified":true,"inventoryExactRoutineAndTriggerMetadataVerified":true,"sameMessageScopedAclAndPublicDefaults171Verified":true,"sameFourPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets171Verified":true,"original171CommitAndFreshReadbackVerified":true,"ordinal172SqlSent":true,"sameRunBaseline171Verified":true,"baseline171LedgerSHA256":"6645e58479d177c1599fb68839ea41696bd815595f0cbcb337c2de1ce5dc6f51","original172SourceBytes":3146,"original172SourceSHA256":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","original173SqlSent":false,"original173SourceBytes":1142,"original173SourceSHA256":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","derived173Bytes":1127,"derived173SHA256":"9a3f923ec775e74b31de0218456159383b12a11287eb8db88e9a54bcf1256a3e","original174SourceBytes":1414,"original174SourceSHA256":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","original175SourceBytes":995,"original175SourceSHA256":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","ordinal174SqlSent":true,"ordinal175SqlSent":true,"backgroundJobKindExactFiveAndDormantCleanupDefinitions172Verified":true,"imageCleanupRoutineAndExactPhysicalStoragePolicy173Verified":true,"releaseDeletedTradeInventoryTriggerAndEmptyRepair174Verified":true,"videoCleanupRoutineAndExactPhysicalStoragePolicy175Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets175Verified":true,"samePublicDefaultAclAndPriorMetadata175Verified":true,"allFourOrdinalCommitAndFreshReadbackVerified":true,"ordinal176SqlSent":true,"sameRunBaseline175Verified":true,"baseline175LedgerSHA256":"38047cc302c9cf802350da67d915da88f04af12a7be6ec70b08c3bd6dbdfd835","original176SqlSent":false,"original176SourceBytes":175,"original176SourceSHA256":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","derived176Bytes":160,"derived176SHA256":"47951ffa94cf602bd3aaf7f7f664c9d635b244d5c45a2889ddff1c777476e28a","original177SqlSent":false,"original177SourceBytes":499,"original177SourceSHA256":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","derived177Bytes":484,"derived177SHA256":"65fe86b1e0baee673f4472195914460fc172f3bd6ae40086eb3f5f6c8f2c73fe","original178SqlSent":false,"original178SourceBytes":103,"original178SourceSHA256":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","derived178Bytes":88,"derived178SHA256":"a8447783d3453a7da429294af5d19816a8df6b63110cb6b51ee98d57283a63f3","original179SourceBytes":1729,"original179SourceSHA256":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","original180SourceBytes":282,"original180SourceSHA256":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","ordinal179SqlSent":true,"ordinal180SqlSent":true,"dormantCallExpiryServiceOnly176Verified":true,"statusHelperExactAclAndStoredBody177Verified":true,"legacyWaitlistPositionServiceOnly178Verified":true,"publicRatingsRoutineExactBody179Verified":true,"legacyNearbyRoutineExactAclAndDefaults180Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets180Verified":true,"samePriorMetadataAndPublicDefaultAcl180Verified":true,"allFiveOrdinalCommitAndFreshReadbackVerified":true,"ordinal181SqlSent":true,"sameRunBaseline180Verified":true,"baseline180LedgerSHA256":"995ad537d24e11fb312ae66f648b2b9d0d071b344feb150e317491977622489a","original181SourceBytes":489,"original181SourceSHA256":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","ordinal182SqlSent":true,"original182SourceBytes":1107,"original182SourceSHA256":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","ordinal183SqlSent":true,"original183SourceBytes":524,"original183SourceSHA256":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","ordinal184SqlSent":true,"original184SourceBytes":450,"original184SourceSHA256":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","ordinal185SqlSent":true,"original185SourceBytes":548,"original185SourceSHA256":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","ordinal186SqlSent":true,"original186SourceBytes":963,"original186SourceSHA256":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","itemMediaMetadataExactPhysicalPublicPolicyAndCurrentItems23Rte181Verified":true,"videoLikeToggleRoutineExactBodyAndAcl182Verified":true,"videoLikesPolicyIdentityTableAclAndUntouchedColumnAcl183Verified":true,"wishlistWildcardRoutineExactBody184Verified":true,"videoViewCounterRoutineExactLanguageBodyAndAcl185Verified":true,"twelveAuthenticatedRpcExactAclsAndRetainedOids186Verified":true,"sameSixPhysicalStoragePolicyIdentitiesAndThreePrivateBuckets186Verified":true,"samePriorMetadataAndPublicDefaultAcl186Verified":true,"allSixOrdinalCommitAndFreshReadbackVerified":true,"ordinal187SqlSent":true,"sameRunBaseline186Verified":true,"baseline186LedgerSHA256":"61e05acdb440d65f9c75b40830e987c154b54a68c31796f5d9b644c8b41b72f9","original187SourceSHA256":"a19762e407a34699e6f6c4194312fc6d6a32975d1d80a0060ca78b1187af481c","original187SourceBytes":22615,"original187SqlSent":false,"derived187Bytes":22601,"derived187SHA256":"1b9b11210dadcb4ac4f1a1efa4104dfe86b2089e63ee78019046ae45ff2f28f7","derived187WrapperOnlyVerified":true,"avatarBucketSingleExistingSameValueMetadataUpdate187Verified":true,"avatarBucketExactFkAndTriggerSafety187Verified":true,"globalPhysicalCatalogDirectoryDelta187Verified":true,"exactPriorTenRoutineBodyChangesAndTwoNewRoutines187Verified":true,"exactTableAclAndFourPhysicalPolicyChanges187Verified":true,"samePriorSixAndTwoNewPhysicalAvatarPolicyIdentities187Verified":true,"videoViewersCompositePrimaryKeyForeignKeysAndInternalTriggers187Verified":true,"samePrivateBucketProjection187Verified":true,"derived187CommitAndFreshReadbackVerified":true,"ordinal188SqlSent":true,"post187MessagesFiveAuthenticatedInsertColumnGrantsRevoked":true,"post187MessagesReadAtUpdateGrantRetained":true,"post187MessagesOtherColumnMetadataAndGrantsUnchanged":true,"post187AnonymousAndAuthenticatedInsertDeniedIncludingSetRoles":true,"sameRunBaseline187Verified":true,"baseline187LedgerSHA256":"1b7a01ff28c0e61d6a8d087014097940c7904d2e5d13a5473bfcf845e3eb5620","original188SourceSHA256":"3961de64e2e9416132373c23cea6acd0cf4c4f17cabafee810125a5e48cd1b69","original188SourceBytes":6204,"original188SqlSent":false,"derived188Bytes":6189,"derived188SHA256":"b86d7b7bd0001c3243a86874aa8d7cca87cf8204c45a62364d19b44ea11d82ee","derived188WrapperOnlyVerified":true,"mediaCleanupSixthJobKindExactCheckAndEmptyJobs188Verified":true,"fourDormantRoutineBodiesMetadataAcls188Verified":true,"sevenExactPhysicalRowTriggersAndAttributeBindings188Verified":true,"allOtherPriorMetadataAndEightPhysicalStoragePolicyBindings188Verified":true,"derived188CommitAndFreshReadbackVerified":true,"ordinal189SqlSent":true,"baseline188LedgerSHA256":"831fa937498eea7280032c780b0f6540d1018f5652e520a3e5ac25817c11ba23","sameRunCompleteBaseline188Verified":true,"original189SourceBytes":6871,"original189SourceSHA256":"2757bcdb360a18b117de76e0e53c919b5d93331c5041f7800136fce6035e648a","original189SqlSent":false,"derived189Bytes":6857,"derived189SHA256":"c13e077d3082fd8530b5aa29ebd6c01b929adf109d31a54a73666234591cc47f","derived189WrapperOnlyVerified":true,"ordinal189CommitAndFreshReadbackVerified":true,"ordinal190SqlSent":true,"original190SourceBytes":431,"original190SourceSHA256":"46b68650f814a38e9563f9bd7f49c098d69b428bb29a8a69e93c19d7a638947b","ordinal190CommitAndFreshReadbackVerified":true,"ordinal191SqlSent":true,"original191SourceBytes":5585,"original191SourceSHA256":"cb1d7d5ba48fbe085f699d7aa87d9ce8ce4a4aa03b8b704e5c9eeafca96e7684","original191SqlSent":false,"derived191Bytes":5570,"derived191SHA256":"83ca5d4a5f541164b95d6765102a3abd5a8fdcb742ba5a66a44cf41bedf97a05","derived191WrapperOnlyVerified":true,"ordinal191CommitAndFreshReadbackVerified":true,"ordinal192SqlSent":true,"original192SourceBytes":1080,"original192SourceSHA256":"7d773ac97855d8934c56aa7c8737805c0827b75feacdf187df58a5b90c7ad3b9","ordinal192CommitAndFreshReadbackVerified":true,"ordinal193SqlSent":true,"original193SourceBytes":153,"original193SourceSHA256":"19a243846372ab7c5d159f1c6135e18dfdd8d3464f77eb56ef7808e71cc83645","ordinal193CommitAndFreshReadbackVerified":true,"ordinal194SqlSent":true,"original194SourceBytes":5957,"original194SourceSHA256":"3263cafa35a0327c957ab8397c3ac23ac19d958f1551671e3bf65d98ece227b1","original194SqlSent":false,"derived194Bytes":5943,"derived194SHA256":"a77b9581de08511fd26883c23323640e8367c9db3d4ac14834aa963240615145","derived194WrapperOnlyVerified":true,"ordinal194CommitAndFreshReadbackVerified":true,"ordinal195SqlSent":true,"original195SourceBytes":1605,"original195SourceSHA256":"59ce0fe1611de838a3ce38a46be64d83d9b3a39f9a0b9fdc40033bf08c88422e","ordinal195CommitAndFreshReadbackVerified":true,"ordinal196SqlSent":true,"original196SourceBytes":1756,"original196SourceSHA256":"c7cd1a361072a17f0ec76e25b4ea522d162e1b57f96c620c906c04f38f8024d8","ordinal196CommitAndFreshReadbackVerified":true,"ordinal197SqlSent":true,"original197SourceBytes":967,"original197SourceSHA256":"3db566b7f4a8d832671f9f577b732b7f004f88e059acd58cc633cc0bcc46b09f","ordinal197CommitAndFreshReadbackVerified":true,"ordinal198SqlSent":true,"original198SourceBytes":698,"original198SourceSHA256":"def3bd5903ffc249f7c68ac1da54676b74cfad50d4a8752adaff34381b191dd9","ordinal198CommitAndFreshReadbackVerified":true,"ordinal199SqlSent":true,"original199SourceBytes":1086,"original199SourceSHA256":"915dc5e9bd40efcf8f4fb6f21769e4563572464255452d93ca446e10145b9ce1","ordinal199CommitAndFreshReadbackVerified":true,"allElevenPerOrdinalPhysicalCatalogAclAndDependencyTransitionsVerified":true,"allElevenFreshReadOnlySessionsVerified":true,"allEightBoundStoragePolicyIdentitiesAndBucketProjection199Verified":true,"privateSignupTableEmptyAndExactAclVerified":true,"signupLimitsDefaultAclAndRoleDenialsVerified":true,"exactRawProfileViewBeforeAndAfter189AndBarrier199Verified":true,"blockedItemsPolicyRawAstAndDeparseVerified":true,"physicalMediaGuards192AndDefiner193Verified":true,"rawProfileDirectorySelectDenied199Verified":true,"zeroAppRowsAndNoClientsBeforeOrBetween189Through199Verified":true,"ordinal200SqlSent":true,"ordinal201SqlSent":true,"ordinal202SqlSent":true,"raw199EvidenceCommit":"64e1ed537cee845e24bc82897717f209758b3bb1","raw199EvidenceNode":"53199174659/164742081269/18425524951","raw199EvidenceZipSHA256":"1cefeeaf9782ffc274165aaf23519a2b815a4ae12512d4625c3e4d9e37c7d7f0","raw199EvidenceLedgerSHA256":"63823ebd9e27e9f07a253b3dfbb9598dad15275cb3157c4c3fdf20a371c5bd01","sameRunTypedAndFresh199BridgeVerified":true,"sameRunBounded200And201SourceAdmissionVerified":true,"exactMessageIdempotencyIndexAndFunction200Verified":true,"exactMediaReferenceAvatarPredicate201Verified":true,"zeroAppRowsAndNoClientsBeforeOrBetween200And201Verified":true,"original200SourceSHA256":"306b94715e90dca531f2234ec49cb9d6194fd9a14ffa1d108b36f4a6053d0f05","original200SourceBytes":3630,"original200SqlSent":false,"derived200Bytes":3615,"derived200SHA256":"1245620d039ab8f27ee625532e38ab5664382347ddb901e12dec9bf2b8377ace","ordinal200CommitAndFreshReadbackVerified":true,"original201SourceSHA256":"64675701b777239f407b7cad5b48b7aa43f059d5850d7a47eadc509350f48954","original201SourceBytes":858,"original201SqlSent":false,"derived201Bytes":843,"derived201SHA256":"b7a8fde093d7926a8e85b996a2c812be1f25ce9427749835740ac7e39f937198","ordinal201CommitAndFreshReadbackVerified":true,"original202SourceBytes":1596,"original202SourceSHA256":"d8a7535a279fb67f62e3e9b0aa18f8816c73812b48463d11b3e78f8eaffe9126","original202SqlSent":false,"derived202Bytes":853,"derived202SHA256":"5d612feadb3ab3aa7608b178d15f4f9e799d110b4a2c5685fab28771721ce90f","omitted202Spans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[31,48],"bytes":728,"sha256":"9a25b8dcc53b126b27fdbca770cab80d0323d7cfd3876ae22255697b4e391d60"},{"lines":[50,50],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"ordinal202CommitAndFreshReadbackVerified":true,"ordinal203SqlSent":true,"original203SourceBytes":2109,"original203SourceSHA256":"8021b77c4baea6a39373a90988435fa21457084f121880fdc1b19082b4960977","original203SqlSent":false,"derived203Bytes":2094,"derived203SHA256":"a9a2fa7ea9a0bd333c23f8c1606693de764f4a1361b03ae995ebe136886a4fd1","omitted203Spans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[59,59],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"ordinal203CommitAndFreshReadbackVerified":true,"ordinal204SqlSent":true,"original204SourceBytes":3231,"original204SourceSHA256":"44e3a0764f06c214729cff13d103e818fc01f11270c38ca5405ff2b2a6c0a90c","original204SqlSent":false,"derived204Bytes":2876,"derived204SHA256":"7a683731ac96d89b971e57c71942f00fad283bc169eda57a258fd606a4ff70c3","omitted204Spans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[16,23],"bytes":340,"sha256":"1a5d51321b5367c736ff88503ff0855369f2aff33f86aa7b5204b24f3df76386"},{"lines":[89,89],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"ordinal204CommitAndFreshReadbackVerified":true,"ordinal205SqlSent":true,"original205SourceBytes":307,"original205SourceSHA256":"4551728e0d6150da5d660ac6413e31c90836c2acb3ff3273fa92feb75303b505","original205SqlSent":false,"derived205Bytes":292,"derived205SHA256":"d9f694e21c174541e34fd89114e12648d721c633361631263f2cf043dfca4f78","omitted205Spans":[{"lines":[1,1],"bytes":7,"sha256":"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"},{"lines":[9,9],"bytes":8,"sha256":"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"}],"ordinal205CommitAndFreshReadbackVerified":true,"ordinal206SqlSent":false,"raw201EvidenceCommit":"732d0836597bcfa3af4ec77766a1220124b46162","raw201EvidenceNode":"53211100495/164779903156/18430926534","raw201EvidenceZipSHA256":"d4fc33333880de538a45c3746c2410db2b8f6728a34a529500af336e5e4e5bda","raw201EvidenceLedgerSHA256":"838766d0712bba28e552a8d4cdff43df6a55edb386ed196a5e17eb72064b0eee","sameRunTypedAndFresh201BridgeVerified":true,"allFourBounded202Through205SourceAdmissionsVerified":true,"historicalTopLevel202And204DmlOmitted":true,"exactAvatarQueueRoutineAndStorageWhenTrigger202Verified":true,"exactAvatarReservationForeignKeyAndPrimaryIndex203Verified":true,"exactPriorReservationAndEveryPhysicalDependencyRetired204Verified":true,"exactAvatarRetiredPathHashAndToastMetadata204Verified":true,"exactFiveDormantAvatarRoutineIdentitiesBodiesAndACLsVerified":true,"exactThreeAvatarTriggerIdentitiesAndPhysicalDependenciesVerified":true,"exactRestrictiveAvatarDeletePolicy205Verified":true,"allPriorCatalogRoleBucketAndPrivacyMetadataInvariant202Through205Verified":true,"zeroAppRowsAndNoClientsBeforeOrBetween202Through205Verified":true,"allFourPerOrdinalCommitAndFreshReadbackVerified":true}' >"$r/schema-205-anchored-ledger.json" || rc=1; fi
    else rc=1; fi
  elif [[ $rc = 0 ]]; then rc=1; fi
  printf '{"stage":"%s","exitCode":%d,"engineSupported":%s,"isolatedBridge":%s,"ownedBridgeIPv6Disabled":%s,"scopedFilterVerified":%s,"databaseConfigVerified":%s,"noDefaultRouteObserved":%s,"isolationVerified":%s,"cleanupVerified":%s,"databaseContainerStarted":%s,"databaseStarted":%s,"databaseReady":%s,"startupObservation":"%s","temporaryPidSeen":%s,"finalPid1Seen":%s,"finalProcessNameCategory":"%s","postgresMajor":%d,"postgresVersionNum":%d,"networkWorkersDisabled":%s,"noTcpListener":%s,"tcpListenerClass":"%s","noApplicationTcpListener":%s,"dockerEmbeddedDnsOnly":%s,"dockerDnsSocketOwnerVerified":%s,"dockerDnsNatVerified":%s,"baseRolesAndExtensionsSchema":%s,"authSchema":%s,"storageSchema":%s,"authUsersTable":%s,"storageObjectsTable":%s,"authUsersCount":%s,"selectedExtensionPackagesAvailable":%s,"databaseIsolationVerified":%s,"twoServiceIsolationVerified":%s,"disjointPrivateSubnetVerified":%s,"databaseUdpListenersVerified":%s,"mailpitContainerStarted":%s,"mailpitConfigVerified":%s,"mailpitSocketsVerified":%s,"twoMemberNetworkVerified":%s,"mailpitReady":%s,"crossPeerHttpReady":%s,"mailpitMessagesCount":%s,"smtpAction":false,"authStarted":%s,"appMigrationsApplied":%s,"appReplayAttempted":%s,"appFullChainApplied":false,"providerActions":false,"databasePrivateTcpListenerVerified":%s,"dbHbaVerified":%s,"bootstrapRoleScramVerified":%s,"authRoleIdentityVerified":%s,"reservedAuthAddressVerified":%s,"authRolePasswordChanged":%s,"authNetworkConnectionProven":%s,"authMigratorConfigVerified":%s,"threeMemberNetworkVerified":%s,"authEgressRestricted":%s,"authRoleAttributesAndMembershipsUnchanged":%s,"authPlatformMigrationVerified":%s,"authHistoryVerified":%s,"authTablesEmpty":%s,"authMigratorRemoved":%s,"authRuntimeConfigVerified":%s,"authRuntimeIsolationVerified":%s,"authRuntimeListenerVerified":%s,"authRuntimeHealthVerified":%s,"authRuntimeDbConnectionVerified":%s,"authHistoryUnchanged":%s,"authRuntimeRemoved":%s,"reservedRestAddressVerified":%s,"restRoleIdentityVerified":%s,"restRoleScramVerified":%s,"restRoleAttributesAndMembershipsUnchanged":%s,"restStarted":%s,"restNetworkConnectionProven":%s,"restHolderConfigVerified":%s,"fourMemberNetworkVerified":%s,"restNamespaceFiltersVerified":%s,"restConfigVerified":%s,"restProcessVerified":%s,"restSocketsVerified":%s,"restLiveVerified":%s,"restReadyVerified":%s,"restRemoved":%s,"restHolderRemoved":%s,"reservedStorageAddressVerified":%s,"storageRoleIdentityVerified":%s,"storageRoleScramVerified":%s,"storageRoleAttributesAndMembershipsUnchanged":%s,"storageStarted":%s,"storageNetworkConnectionProven":%s,"storagePlatformMigrationsApplied":%s,"storageMigratorConfigVerified":%s,"storageMigratorNetworkVerified":%s,"storageMigratorProcessVerified":%s,"storageMigratorEgressVerified":%s,"storageHistoryVerified":%s,"storageBucketsObjectsEmpty":%s,"storageMigratorRemoved":%s,"storageRuntimeConfigVerified":%s,"storageRuntimeIsolationVerified":%s,"storageRuntimeListenerVerified":%s,"storageRuntimeStatusVerified":%s,"storageRuntimeHealthVerified":%s,"storageRuntimeDbConnectionVerified":%s,"storageHistoryUnchanged":%s,"storageRuntimeFileStoreState":"%s","storageRuntimeRemoved":%s,"appPostPairVerified":%s,"appPostWorkersVerified":%s,"appPostBaseVerified":%s,"appPostCatalogsVerified":%s,"appPostMetadataVerified":%s,"appPostRowsVerified":%s,"appPostMailVerified":%s,"appPostTcpEmpty":%s,"appPrefixOrdinalStates":"%s","appPrefixAttemptedAdditional":%d,"appPrefixCommittedAdditional":%d,"appPrefixMetadataVerifiedAdditional":%d,"appPrefixOmittedAdditional":%d,"appPrefixLastVerifiedOrdinal":%d,"appPrefix135Verified":%s,"appPrefix131ExplicitOmissionVerified":%s,"appPrefix131OmittedCandidateSHA256":"%s","appPrefix133MarkerState":"%s","appPrefix133PipelineOk":%s,"appPrefix133CommitOutcome":"%s","appPrefix128DerivativeAttempted":%s,"appPrefix128DerivativeCommitted":%s,"appPrefix128DerivativeMetadataVerified":%s,"appPrefix128DerivativeSourceSHA256":"%s","appPrefix128DerivativeCandidateSHA256":"%s","appPrefix130MarkerState":"%s","appPrefix130PipelineOk":%s,"appPrefix130CommitOutcome":"%s","appPrefix119MarkerState":"%s","appPrefix119PipelineOk":%s,"appPrefix119CommitOutcome":"%s","appPrefixNoPgCronVerified":%s,"appPrefix115DerivativeAttempted":%s,"appPrefix115DerivativeCommitted":%s,"appPrefix115DerivativeMetadataVerified":%s,"appPrefix115DerivativeSourceSHA256":"%s","appPrefix115DerivativeCandidateSHA256":"%s","appPrefix112DerivativeAttempted":%s,"appPrefix112DerivativeCommitted":%s,"appPrefix112DerivativeMetadataVerified":%s,"appPrefix112DerivativeSourceSHA256":"%s","appPrefix112DerivativeCandidateSHA256":"%s","appPrefix109NoListenerPreVerified":%s,"appPrefix109LocalNotifyCommitted":%s,"appPrefix109NoListenerPostVerified":%s,"appPrefix102MarkerState":"%s","appPrefix102PipelineOk":%s,"appPrefix102CommitOutcome":"%s","appPrefixNoPgNetVerified":%s,"appPrefix90DerivativeAttempted":%s,"appPrefix90DerivativeCommitted":%s,"appPrefix90DerivativeMetadataVerified":%s,"appPrefix90DerivativeSourceSHA256":"%s","appPrefix90DerivativeCandidateSHA256":"%s","appPrefix92DerivativeAttempted":%s,"appPrefix92DerivativeCommitted":%s,"appPrefix92DerivativeMetadataVerified":%s,"appPrefix92DerivativeSourceSHA256":"%s","appPrefix92DerivativeCandidateSHA256":"%s","appPrefixDerivativeAttempted":%s,"appPrefixDerivativeCommitted":%s,"appPrefixDerivativeMetadataVerified":%s,"appPrefixDerivativeSourceSHA256":"%s","appPrefixDerivativeCandidateSHA256":"%s","appStockPolicyHookVerified":%s,"appTrancheOriginalBytesVerified":%s,"appTranchePreconditionsVerified":%s,"appOrdinal1Executed":%s,"appOrdinal1MetadataVerified":%s,"appOrdinal2DuplicateOmitted":%s,"appOrdinal3Executed":%s,"appOrdinal3MetadataVerified":%s,"appOrdinal4DuplicateOmitted":%s,"appTranche1Verified":%s}\n' \
    "$stage" "$rc" "$ver_ok" "$network_ok" "$v6_disabled" "$filter_ok" "$config_ok" "$route_ok" "$probe_ok" "$clean" "$container_started" "$db_started" "$db_ready" "$startup_observation" "$temporary_pid_seen" "$final_pid1_seen" "$final_comm" "$pg_major" "$pg_version_num" "$workers_off" "$no_tcp" "$tcp_listener_class" "$no_app_tcp" "$dns_only" "$dns_owner_verified" "$dns_nat_verified" "$base_roles" "$auth_schema" "$storage_schema" "$auth_table" "$storage_table" "$auth_count" "$extension_packages" "$db_isolation_ok" "$two_service_isolation_ok" "$disjoint_subnet" "$db_udp_ok" "$mail_started" "$mail_config_ok" "$mail_sockets_ok" "$two_members" "$mail_ready" "$cross_peer_http" "$mail_count" "$auth_runtime_started" "$app_any" "$app_replay_attempted" "$db_private_listener" "$hba_ok" "$bootstrap_scram" "$auth_role_identity" "$reserved_auth_ip" "$auth_role_password" "$auth_history_ok" "$auth_config_ok" "$auth_three_members" "$auth_egress_ok" "$auth_role_same" "$auth_history_ok" "$auth_history_ok" "$auth_empty" "$auth_removed" "$auth_runtime_config" "$auth_runtime_isolation" "$auth_runtime_listener" "$auth_runtime_health" "$auth_runtime_db" "$auth_history_unchanged" "$auth_runtime_removed" "$rest_reserved" "$rest_role_identity" "$rest_role_scram" "$rest_role_same" "$rest_started" "$rest_db" "$rest_holder_config" "$rest_four_members" "$rest_filters" "$rest_config" "$rest_process" "$rest_sockets" "$rest_live" "$rest_ready" "$rest_removed" "$rest_holder_removed" "$storage_reserved" "$storage_role_identity" "$storage_role_scram" "$storage_role_same" "$storage_runtime_started" "$storage_history" "$storage_history" "$storage_config" "$storage_three_members" "$storage_process" "$storage_egress" "$storage_history" "$storage_empty" "$storage_removed" "$storage_runtime_config" "$storage_runtime_isolation" "$storage_runtime_listener" "$storage_runtime_status" "$storage_runtime_health" "$storage_runtime_db" "$storage_history_same" "$storage_runtime_file_state" "$storage_runtime_removed" "$app_post_pair" "$app_post_workers" "$app_post_base" "$app_post_catalogs" "$app_post_metadata" "$app_post_rows" "$app_post_mail" "$app_post_tcp_empty" "$app_prefix_states" "$app_prefix_attempted" "$app_prefix_committed" "$app_prefix_metadata_verified" "$app_prefix_omitted" "$app_prefix_last_verified" "$app_prefix_complete" "$app_131_omission" "$app_131_candidate_sha" "$app_133_marker_state" "$app_133_pipeline_ok" "$app_133_commit_outcome" "$app_d128_attempted" "$app_d128_committed" "$app_d128_verified" "$app_d128_source_sha" "$app_d128_candidate_sha" "$app_130_marker_state" "$app_130_pipeline_ok" "$app_130_commit_outcome" "$app_119_marker_state" "$app_119_pipeline_ok" "$app_119_commit_outcome" "$app_no_pgcron_verified" "$app_d115_attempted" "$app_d115_committed" "$app_d115_verified" "$app_d115_source_sha" "$app_d115_candidate_sha" "$app_d112_attempted" "$app_d112_committed" "$app_d112_verified" "$app_d112_source_sha" "$app_d112_candidate_sha" "$app_notify109_pre_verified" "$app_notify109_committed" "$app_notify109_post_verified" "$app_102_marker_state" "$app_102_pipeline_ok" "$app_102_commit_outcome" "$app_no_pgnet_verified" "$app_d90_attempted" "$app_d90_committed" "$app_d90_verified" "$app_d90_source_sha" "$app_d90_candidate_sha" "$app_d92_attempted" "$app_d92_committed" "$app_d92_verified" "$app_d92_source_sha" "$app_d92_candidate_sha" "$app_derivative_attempted" "$app_derivative_committed" "$app_derivative_verified" "$app_derivative_source_sha" "$app_derivative_candidate_sha" "$app_stock_policy_hook" "$app_sources_verified" "$app_preflight" "$app_1_applied" "$app_1_post" "$app_2_omitted" "$app_3_applied" "$app_3_post" "$app_4_omitted" "$app_tranche_verified" > "$r/status.json"
  exit "$rc"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
stage=app_exact_source_bytes
python3 .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
app_sources_verified=true
stage=engine_version
version=$(docker version --format '{{.Server.Version}}' 2>/dev/null)
# Engine 28+ has isolated gateway mode, and is newer than the CVE-2024-29018 DNS fix in 26.0.0.
# Reject prerelease/non-numeric versions, rather than treating them as automatically patched.
[[ $version =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)$ && ${BASH_REMATCH[1]} -ge 28 ]]
ver_ok=true
stage=image_pull
# This official image is preloaded by the trusted host only, before the private network exists.
docker pull --platform linux/amd64 "$pin" >"$w/pull.log" 2>&1
imageid=$(docker image inspect -f '{{.Id}}' "$pin")
[[ $imageid =~ ^sha256:[a-f0-9]{64}$ ]]
docker image inspect "$pin" | python3 -c 'import json,sys; o=json.load(sys.stdin)[0]; assert (o["Os"],o["Architecture"]) == ("linux","amd64"); assert sys.argv[1] in o["RepoDigests"]; assert set(o["Config"].get("Volumes") or {}) <= {"/var/lib/postgresql/data"}; assert o["Config"]["Entrypoint"]==["docker-entrypoint.sh"], "official_entrypoint"' "$pin"
stage=mailpit_image_pull
docker pull --platform linux/amd64 "$mailpin" >"$w/mail-pull.log" 2>&1
mailimageid=$(docker image inspect -f '{{.Id}}' "$mailpin")
[[ $mailimageid =~ ^sha256:[a-f0-9]{64}$ ]]
docker image inspect "$mailpin" >"$w/mail-image.json"
python3 -c '
import json,sys
o=json.load(open(sys.argv[1]))[0]; c=o["Config"]
assert (o["Os"],o["Architecture"])==("linux","amd64") and sys.argv[2] in o["RepoDigests"]
assert c["Entrypoint"]==["/mailpit"] and not c.get("Volumes")
# Image defaults are immutable; reject environment keys other than inert OS metadata.
e=dict(v.split("=",1) for v in c.get("Env",[]))
assert set(e)<={"PATH","TZ","SSL_CERT_FILE"}, "mailpit_image_env"
' "$w/mail-image.json" "$mailpin"
stage=auth_image_pull
docker pull --platform linux/amd64 "$authpin" >"$w/auth-pull.log" 2>&1
authimageid=$(docker image inspect -f '{{.Id}}' "$authpin")
[[ $authimageid = sha256:2a33d094cb4af09ddf618caec6ad45ada2588b4cb9bb058113004591639435b5 ]]
docker image inspect "$authpin" >"$w/auth-image.json"
python3 -c '
import json,sys
o=json.load(open(sys.argv[1]))[0]; c=o["Config"]
assert (o["Os"],o["Architecture"])==("linux","amd64") and sys.argv[2] in o["RepoDigests"]
assert c["User"]=="supabase" and not c["Entrypoint"] and c["Cmd"]==["auth"] and not c.get("Volumes")
e=dict(v.split("=",1) for v in c["Env"]); assert set(e)=={"PATH","GOTRUE_DB_MIGRATIONS_PATH"}
assert e["GOTRUE_DB_MIGRATIONS_PATH"]=="/usr/local/etc/auth/migrations"
' "$w/auth-image.json" "$authpin"
stage=rest_image_pull
restpin='postgrest/postgrest@sha256:5098cf05ce4a0fbbccff855f8d3c05238187db1698267e5d8af0281e24533337'
docker pull --platform linux/amd64 "$restpin" >"$w/rest-pull.log" 2>&1
restimageid=$(docker image inspect -f '{{.Id}}' "$restpin")
[[ $restimageid = sha256:471ab3e35906f71ebb52d4c36a68269a16e203571b9ea87d7f2261edf605aebe ]]
docker image inspect "$restpin" | python3 -c '
import json,sys
o=json.load(sys.stdin)[0]; c=o["Config"]
assert (o["Os"],o["Architecture"])==("linux","amd64") and sys.argv[1] in o["RepoDigests"]
assert c["User"]=="1000" and not c.get("Entrypoint") and c["Cmd"]==["/bin/postgrest"] and not c.get("Volumes") and not c.get("Env")
' "$restpin"
stage=storage_image_pull
storagepin='supabase/storage-api@sha256:7659147e35bbfd8391272395dc49e5a2d30b03c8a513c1dad114f5f2bace200e'
docker pull --platform linux/amd64 "$storagepin" >"$w/storage-pull.log" 2>&1
storageimageid=$(docker image inspect -f '{{.Id}}' "$storagepin")
[[ $storageimageid = sha256:723d961bce7d84a6383fa8c597bce246159e3c6af790007997887de15dc7c7b6 ]]
docker image inspect "$storagepin" >"$w/storage-image.json"
python3 -c '
import json,sys
o=json.load(open(sys.argv[1]))[0]; c=o["Config"]
assert (o["Os"],o["Architecture"])==("linux","amd64") and sys.argv[2] in o["RepoDigests"]
assert not c["User"] and c["Entrypoint"]==["docker-entrypoint.sh"] and c["Cmd"]==["node","dist/start/server.js"] and not c.get("Volumes") and c["WorkingDir"]=="/app"
pairs=[v.split("=",1) for v in c["Env"]]; e=dict(pairs); assert len(e)==len(pairs) and set(e)=={"PATH","NODE_VERSION","VERSION"}
' "$w/storage-image.json" "$storagepin"
stage=select_private_subnet
# Read-only local inventory, no remote requests. Reject malformed entries;
# select a /29 disjoint from all known specific IPv4 routes, addresses and IPAM ranges.
docker network ls -q --no-trunc >"$w/prior-net-ids"
while IFS= read -r prior; do
  [[ $prior =~ ^[a-f0-9]{64}$ ]]
  docker network inspect "$prior" >"$w/prior-net-$prior.json"
done <"$w/prior-net-ids"
ip -4 -j route show table all >"$w/routes.json"
ip -4 -j addr show >"$w/addresses.json"
private_spec=$(python3 -c '
import ipaddress as ip,json,pathlib,sys
p=pathlib.Path(sys.argv[1]); occupied=[]
def put(v):
 n=ip.ip_network(v,strict=False)
 if n.version==4 and n.prefixlen: occupied.append(n)
for r in json.load(open(p/"routes.json")):
 dst=r.get("dst")
 if dst is None or dst=="default": continue
 put(dst)
for iface in json.load(open(p/"addresses.json")):
 for a in iface.get("addr_info",[]):
  if a["family"]=="inet": put(a["local"]+"/"+str(a["prefixlen"]))
for f in sorted(p.glob("prior-net-*.json")):
 for n in json.load(open(f)):
  for item in n["IPAM"].get("Config") or []:
   if item.get("Subnet"): put(item["Subnet"])
for block in ("10.203.0.0/16","172.29.0.0/16","192.168.240.0/20"):
 for n in ip.ip_network(block).subnets(new_prefix=29):
  if not any(n.overlaps(o) for o in occupied):
   print(n,n.network_address+2,n.network_address+3,n.network_address+4,n.network_address+5,n.network_address+6); sys.exit(0)
sys.exit(1)
' "$w")
read -r subnet dbip mailip authip restip storageip <<<"$private_spec"
# Exact deterministic private addresses; Auth and REST start only at later gates.
python3 -c 'import ipaddress as ip,sys; n=ip.ip_network(sys.argv[1],strict=True); assert n.version==4 and n.prefixlen==29; assert tuple(ip.ip_address(x) for x in sys.argv[2:])==tuple(n.network_address+i for i in (2,3,4,5,6))' "$subnet" "$dbip" "$mailip" "$authip" "$restip" "$storageip"
disjoint_subnet=true; reserved_auth_ip=true; rest_reserved=true; storage_reserved=true
stage=network_create
absent_bridge
existing_network=$(docker network ls --filter "name=^${net}$" -q)
[[ -z $existing_network ]]
netid=$(docker network create --driver bridge --internal --ipv6=false --subnet "$subnet" --label "hypou.probe=$mark" \
  --opt "com.docker.network.bridge.name=$bridge" \
  --opt com.docker.network.bridge.gateway_mode_ipv4=isolated \
  --opt com.docker.network.bridge.gateway_mode_ipv6=isolated "$net")
[[ $netid =~ ^[a-f0-9]{64}$ ]]
inspect_network_meta(){
  docker network inspect "$netid" | python3 -c 'import json,sys; o=json.load(sys.stdin)[0]; assert o["Internal"] and not o["EnableIPv6"] and o["Driver"]=="bridge", "network_internal_ipv4_only"; assert o["Options"]["com.docker.network.bridge.name"]==sys.argv[1], "network_bridge_name"; assert o["Options"]["com.docker.network.bridge.gateway_mode_ipv4"]=="isolated" and o["Options"]["com.docker.network.bridge.gateway_mode_ipv6"]=="isolated", "network_gateway_modes"; assert o["Labels"]["hypou.probe"]==sys.argv[2] and o["Id"]==sys.argv[3], "network_ownership"; assert len(o["IPAM"]["Config"])==1 and o["IPAM"]["Config"][0]["Subnet"]==sys.argv[4], "network_subnet_exact"; members=o.get("Containers") or {}; assert set(members)==set(sys.argv[5:]), "network_members_exact"' "$bridge" "$mark" "$netid" "$subnet" "$@"
}
read_bridge_ifindex(){
  ip -j -d link show dev "$bridge" | python3 -c 'import json,sys; o=json.load(sys.stdin); assert len(o)==1 and o[0]["ifname"]==sys.argv[1] and o[0]["linkinfo"]["info_kind"]=="bridge", "bridge_device_kind"; print(o[0]["ifindex"])' "$bridge"
}
stage=network_meta_initial; inspect_network_meta
stage=bridge_ownership; ifindex=$(read_bridge_ifindex); [[ $ifindex =~ ^[1-9][0-9]*$ && $bridge =~ ^h42a[a-z0-9]{8}$ ]]
# Docker's IPv6 gateway isolation setup is conditional on IPv6 IPAM in v28.
# The just-created owned bridge may otherwise acquire a kernel link-local address on carrier-up.
# Disable IPv6 on this interface only, before the inert container is created or started.
stage=bridge_ipv6_disable
key="net.ipv6.conf.$bridge.disable_ipv6"
value=$(sudo -n sysctl -n "$key"); [[ $value = 0 || $value = 1 ]]
if [[ $value = 0 ]]; then
  inspect_network_meta; actual_ifindex=$(read_bridge_ifindex); [[ $actual_ifindex = "$ifindex" ]]
  sudo -n sysctl -q -w "$key=1" >/dev/null
fi
value=$(sudo -n sysctl -n "$key"); [[ $value = 1 ]]; v6_disabled=true
inspect_network(){
  local phase=$1 actual; shift
  stage="${phase}_network_meta"; inspect_network_meta "$@"
  stage="${phase}_bridge_ifindex"; actual=$(read_bridge_ifindex); [[ $actual = "$ifindex" ]]
  stage="${phase}_bridge_ipv6"; value=$(sudo -n sysctl -n "$key"); [[ $value = 1 ]]
  stage="${phase}_bridge_addr"
  ip -j addr show dev "$bridge" | python3 -c 'import json,sys; o=json.load(sys.stdin); assert len(o)==1 and o[0]["ifindex"]==int(sys.argv[1]), "bridge_addr_identity"; a=o[0].get("addr_info",[]); assert not any(i.get("family")=="inet" for i in a), "bridge_ipv4_present"; assert not any(i.get("family")=="inet6" for i in a), "bridge_ipv6_present"; assert not a,"bridge_address_present"' "$ifindex"
}
inspect_network initial; network_ok=true
stage=install_scoped_filter
# Restrict only this random bridge. Do not flush/change policy or touch other daemon rules.
for bin in iptables ip6tables; do
  for chain in INPUT OUTPUT FORWARD FORWARD; do
    case "$chain" in
      INPUT) spec=(-i "$bridge");;
      OUTPUT) spec=(-o "$bridge");;
      FORWARD) if [[ ${fwd:-0} = 0 ]]; then spec=(-i "$bridge" '!' -o "$bridge"); fwd=1; else spec=(-o "$bridge" '!' -i "$bridge"); fwd=0; fi;;
    esac
    # Append only after successful insertion; verify exact rule again before start.
    sudo -n "$bin" -w 4 -I "$chain" 1 "${spec[@]}" -m comment --comment "$mark" -j DROP
    owned_rules+=("$bin $chain ${spec[*]}")
  done
done
check_filter(){
  local entry bin chain spec first expected count
  for entry in "${owned_rules[@]}"; do
    read -ra fields <<<"$entry"; bin=${fields[0]}; chain=${fields[1]}; spec=("${fields[@]:2}")
    rule "$bin" -C "$chain" "${spec[@]}" >/dev/null 2>&1 || return 1
  done
  [[ ${#owned_rules[@]} = 8 ]] || return 1
  for bin in iptables ip6tables; do
    for chain in INPUT OUTPUT FORWARD; do
      count=1; [[ $chain = FORWARD ]] && count=2
      first=$(sudo -n "$bin" -w 4 -S "$chain" | awk -v n="$count" '/^-A /{if (++seen <= n) print}') || return 1
      [[ $(printf '%s\n' "$first" | grep -F -c -- "$mark") = "$count" ]] || return 1
    done
  done
}
check_filter; filter_ok=true
stage=prepare_blank_db
# Official release 17.12.0.012 source 29a3c686fa87d94292a93b904f14b79e301bcf51, Dockerfile-17.
# The official key helper writes under /etc/postgresql-custom. Preserve immutable image config:
# use the same local urandom mechanism in a private tmpfs, set both key-script GUCs, then exec
# the official entrypoint with its bundled base migrations. No host files are mounted.
password=$(openssl rand -hex 32); [[ $password =~ ^[a-f0-9]{64}$ ]]
printf 'POSTGRES_PASSWORD=%s\nPGPASSWORD=%s\nPOSTGRES_USER=supabase_admin\nPOSTGRES_DB=postgres\nPOSTGRES_HOST=/var/run/postgresql\n' "$password" "$password" >"$w/db.env"
unset password
# Build expected HBA bytes independently for live match; no secrets in this file.
expected_hba=$(printf '%s\n' 'local all supabase_admin,postgres scram-sha-256' 'local all all reject' "host postgres supabase_auth_admin $authip/32 scram-sha-256" "host postgres authenticator $restip/32 scram-sha-256" "host postgres supabase_storage_admin $storageip/32 scram-sha-256" 'host all all 0.0.0.0/0 reject' 'host all all ::/0 reject')
expected_hba_hash=$(printf '%s\n' "$expected_hba" | sha256sum | cut -d' ' -f1)
[[ $expected_hba_hash =~ ^[a-f0-9]{64}$ ]]
wrapper=$(cat <<'SH'
set -eu
umask 077
auth_ip=$1; rest_ip=$2; storage_ip=$3; shift 3
printf '%s\n' 'local all supabase_admin,postgres scram-sha-256' 'local all all reject' "host postgres supabase_auth_admin $auth_ip/32 scram-sha-256" "host postgres authenticator $rest_ip/32 scram-sha-256" "host postgres supabase_storage_admin $storage_ip/32 scram-sha-256" 'host all all 0.0.0.0/0 reject' 'host all all ::/0 reject' >/tmp/j42a-pg_hba.conf
chmod 600 /tmp/j42a-pg_hba.conf
head -c 32 /dev/urandom | od -A n -t x1 | tr -d ' \n' > /tmp/j42a-vault-key
test "$(wc -c </tmp/j42a-vault-key)" = 64
printf '#!/bin/sh\nexec cat /tmp/j42a-vault-key\n' >/tmp/j42a-getkey
chmod 700 /tmp/j42a-getkey
exec docker-entrypoint.sh "$@"
SH
)
preloads='pg_stat_statements,pgaudit,plpgsql,plpgsql_check,pgsodium,auto_explain,pg_tle,plan_filter,supabase_vault'
dbargs=(postgres -c config_file=/etc/postgresql/postgresql.conf -c "listen_addresses=$dbip" -c hba_file=/tmp/j42a-pg_hba.conf -c password_encryption=scram-sha-256 -c port=5432 -c unix_socket_directories=/var/run/postgresql \
  -c "shared_preload_libraries=$preloads" -c cron.launch_active_jobs=off -c archive_mode=off \
  -c pgsodium.getkey_script=/tmp/j42a-getkey -c vault.getkey_script=/tmp/j42a-getkey -c log_min_error_statement=panic)
dbcmd=(-ec "$wrapper" -- "$authip" "$restip" "$storageip" "${dbargs[@]}")
cid=$(docker create --pull never --platform linux/amd64 --name "$cname" --label "hypou.probe=$mark" \
  --network "$net" --ip "$dbip" --dns 127.0.0.1 --cap-drop ALL --security-opt no-new-privileges --read-only \
  --user 100:101 --ipc private --cgroupns private --init=false --pids-limit 128 --memory 2g --no-healthcheck --log-driver none \
  --tmpfs /var/lib/postgresql/data:rw,noexec,nosuid,nodev,size=1024m,uid=100,gid=101,mode=0700 \
  --tmpfs /var/run/postgresql:rw,noexec,nosuid,nodev,size=16m,uid=100,gid=101,mode=0770 \
  --tmpfs /tmp:rw,exec,nosuid,nodev,size=32m,uid=100,gid=101,mode=0700 \
  --env-file "$w/db.env" --entrypoint /bin/sh "$pin" "${dbcmd[@]}")
[[ $cid =~ ^[a-f0-9]{64}$ ]]
rm -- "$w/db.env"
inspect_config(){
  docker inspect "$cid" | python3 -c 'import json,sys
o=json.load(sys.stdin)[0]; h=o["HostConfig"]; c=o["Config"]
assert o["Image"]==sys.argv[1], "image_id"
assert c["Entrypoint"]==["/bin/sh"] and c["Cmd"]==sys.argv[4:], "blank_db_entrypoint_exact"
assert c["User"]=="100:101", "nonroot_postgres_user"
assert c["Healthcheck"]["Test"]==["NONE"] and h["LogConfig"]["Type"]=="none", "no_health_or_logging"
assert h["NetworkMode"]==sys.argv[2], "network_mode"
assert set(o["NetworkSettings"]["Networks"])=={sys.argv[2]}, "container_network_exact"
assert o["NetworkSettings"]["Networks"][sys.argv[2]]["IPAMConfig"]["IPv4Address"]==sys.argv[3], "container_requested_ip_exact"
if o["State"]["Running"]: assert o["NetworkSettings"]["Networks"][sys.argv[2]]["IPAddress"]==sys.argv[3], "container_active_ip_exact"
assert not h["Privileged"] and not h.get("CapAdd") and h["CapDrop"]==["ALL"], "no_capabilities"
assert h["ReadonlyRootfs"], "rootfs_readonly"
assert h["IpcMode"]=="private" and h["CgroupnsMode"]=="private" and not h["PidMode"], "private_namespaces"
assert h.get("Init") is False, "no_pid1_init_shim"
assert not h.get("Devices") and not h.get("DeviceRequests"), "no_devices"
assert not h.get("Binds") and not h.get("VolumesFrom"), "no_host_binds"
assert not h.get("PortBindings") and not h.get("PublishAllPorts") and not h.get("ExtraHosts"), "no_port_or_host_overrides"
assert h["Dns"]==["127.0.0.1"], "dns_loopback"
assert h["SecurityOpt"] in (["no-new-privileges"],["no-new-privileges=true"]), "no_new_privileges"
assert all(not v for v in (o["NetworkSettings"].get("Ports") or {}).values()), "no_published_ports"
allowed={"/var/lib/postgresql/data","/var/run/postgresql","/tmp"}
assert all(m["Type"]=="tmpfs" and m["Destination"] in allowed for m in o.get("Mounts",[])), "tmpfs_mount_only"
assert set(h.get("Tmpfs") or {})==allowed, "tmpfs_config_exact"
assert all("nosuid" in opts.split(",") and "nodev" in opts.split(",") for opts in h["Tmpfs"].values()), "tmpfs_restricted"
env=dict(v.split("=",1) for v in c["Env"]); import re
assert re.fullmatch("[a-f0-9]{64}",env.get("POSTGRES_PASSWORD","")) and env["POSTGRES_PASSWORD"]==env.get("PGPASSWORD"), "fixture_secret"
assert env.get("POSTGRES_USER")=="supabase_admin" and env.get("POSTGRES_DB")=="postgres" and env.get("POSTGRES_HOST")=="/var/run/postgresql", "local_db_settings"' "$imageid" "$net" "$dbip" "${dbcmd[@]}"
}
stage=pre_container_config; inspect_config
stage=pre_filter; check_filter
inspect_network pre
stage=pre_stopped
[[ $(docker inspect -f '{{.State.Running}}' "$cid") = false ]]
config_ok=true
stage=start_blank_db
docker start "$cid" >/dev/null 2>&1; container_started=true
stage=post_container_config; inspect_config
stage=post_filter; check_filter
inspect_network post "$cid"
stage=post_network_inode
pid=$(docker inspect -f '{{.State.Pid}}' "$cid"); [[ $pid =~ ^[1-9][0-9]*$ ]]
running=$(docker inspect -f '{{.State.Running}}' "$cid")
probe_inode=$(sudo -n stat -Lc %i "/proc/$pid/ns/net")
host_inode=$(stat -Lc %i /proc/self/ns/net)
[[ $running = true && $probe_inode =~ ^[0-9]+$ && $host_inode =~ ^[0-9]+$ && $probe_inode != "$host_inode" ]]
for family in -4 -6; do
  if [[ $family = -4 ]]; then stage=post_ipv4_route; else stage=post_ipv6_route; fi
  routes=$(sudo -n nsenter -t "$pid" -n ip "$family" route show default)
  [[ -z $routes ]]
done
route_ok=true
stage=post_interfaces
sudo -n nsenter -t "$pid" -n ip -j link show | python3 -c 'import json,sys; assert {i["ifname"] for i in json.load(sys.stdin)}=={"lo","eth0"}, "interfaces_exact"'
stage=ready_wait
# Official upstream entrypoint 6edb0a8c starts a temporary server, runs bundled init,
# stops it, then execs the final server. PostgreSQL's lock file identifies the actual
# server PID; require PID 1 inside this private PID namespace, not a /proc/comm spelling
# (Nix-wrapped executables can produce different process names).
# Only fixed enums are returned from the container, never PID file or command details.
bounded_exec(){
  local limit=$1; shift
  env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" timeout "$limit" docker --host unix:///var/run/docker.sock exec "$@"
}
docker_exec_state(){
  bounded_exec 5s "$1" /bin/sh -c '
    f=/var/lib/postgresql/data/postmaster.pid
    if [ ! -e "$f" ]; then printf absent; exit 0; fi
    if ! IFS= read -r p < "$f"; then printf unreadable; exit 0; fi
    case "$p" in
      1) if c=$(cat /proc/1/comm 2>/dev/null); then
           if [ "$c" = postgres ]; then printf final_named; else printf final_other; fi
         else printf final_comm_unreadable; fi ;;
      ""|*[!0-9]*) printf invalid ;;
      *) if [ "$p" -gt 1 ] 2>/dev/null; then printf temporary; else printf invalid; fi ;;
    esac' 2>/dev/null
}
deadline=$((SECONDS+120))
for _ in {1..120}; do
  (( SECONDS < deadline )) || break
  running=$(docker inspect -f '{{.State.Running}}' "$cid")
  if [[ $running != true ]]; then stage=entrypoint_exited; exit 1; fi
  if ! observed=$(docker_exec_state "$cid"); then stage=readiness_probe_failed; exit 1; fi
  case "$observed" in
    absent|unreadable|invalid) startup_observation=$observed ;;
    temporary) startup_observation=temporary; temporary_pid_seen=true ;;
    final_named|final_other|final_comm_unreadable)
      startup_observation=final_pid1; final_pid1_seen=true; db_started=true
      case "$observed" in final_named) final_comm=postgres;; final_other) final_comm=other;; final_comm_unreadable) final_comm=unreadable;; esac
      if bounded_exec 5s "$cid" pg_isready -t 2 -q -h /var/run/postgresql -U supabase_admin -d postgres >/dev/null 2>&1; then
        startup_observation=socket_ready; db_ready=true; break
      fi ;;
    *) stage=readiness_enum_invalid; exit 1 ;;
  esac
  sleep 1
done
if [[ $db_ready != true ]]; then stage=entrypoint_timeout; exit 1; fi
stage=ready_container_config; inspect_config
stage=ready_filter; check_filter
inspect_network ready "$cid"
stage=ready_network_inode
actual_pid=$(docker inspect -f '{{.State.Pid}}' "$cid"); [[ $actual_pid = "$pid" ]]
actual_inode=$(sudo -n stat -Lc %i "/proc/$pid/ns/net"); [[ $actual_inode = "$probe_inode" ]]
for family in -4 -6; do
  if [[ $family = -4 ]]; then stage=ready_ipv4_route; else stage=ready_ipv6_route; fi
  routes=$(sudo -n nsenter -t "$pid" -n ip "$family" route show default); [[ -z $routes ]]
done
# Exact host PID1 owns the sole DB application TCP listener. DNS is separately
# attributed to the engine with FD/inode and both resolver NAT mappings. No DB
# TCP connection is attempted: AuthIP is reserved but absent in this stage.
prove_dns_socket(){
  local hp=$1 proto=$2 port=$3 owner=$4 fd=$5 ino=$6 main trusted exe target
  [[ $proto = tcp || $proto = udp ]] || return 1
  main=$(systemctl show docker.service --property=MainPID --value 2>/dev/null) || return 1
  [[ $main =~ ^[1-9][0-9]*$ && $owner = "$main" ]] || return 1
  trusted=$(command -v dockerd) || return 1
  trusted=$(readlink -f -- "$trusted" 2>/dev/null) || return 1
  exe=$(sudo -n readlink -- "/proc/$main/exe" 2>/dev/null) || return 1
  [[ $trusted = /*/dockerd && $exe = "$trusted" ]] || return 1
  target=$(sudo -n readlink -- "/proc/$main/fd/$fd" 2>/dev/null) || return 1
  [[ $target = "socket:[$ino]" ]] || return 1
  sudo -n nsenter -t "$hp" -n iptables -w 4 -t nat -C OUTPUT -d 127.0.0.11 -j DOCKER_OUTPUT >/dev/null 2>&1 || return 1
  sudo -n nsenter -t "$hp" -n iptables -w 4 -t nat -C POSTROUTING -d 127.0.0.11 -j DOCKER_POSTROUTING >/dev/null 2>&1 || return 1
  sudo -n nsenter -t "$hp" -n iptables -w 4 -t nat -C DOCKER_OUTPUT -d 127.0.0.11 -p "$proto" --dport 53 -j DNAT --to-destination "127.0.0.11:$port" >/dev/null 2>&1 || return 1
  sudo -n nsenter -t "$hp" -n iptables -w 4 -t nat -C DOCKER_POSTROUTING -s 127.0.0.11 -p "$proto" --sport "$port" -j SNAT --to-source :53 >/dev/null 2>&1 || return 1
}
prove_db_socket(){
  local hp=$1 owner=$2 fd=$3 ino=$4 target actual nspid uid
  [[ $hp = "$owner" && $(docker inspect -f '{{.State.Running}}' "$cid") = true && $(docker inspect -f '{{.State.Pid}}' "$cid") = "$hp" ]] || return 1
  actual=$(sudo -n stat -Lc %i "/proc/$hp/ns/net" 2>/dev/null) || return 1
  [[ $actual = "$probe_inode" && $actual != "$host_inode" ]] || return 1
  # NSS comm names vary under Nix wrappers; identity comes from PID namespace,
  # nonroot UID, exact postmaster lock file and socket inode, not a process name.
  nspid=$(sudo -n awk '/^NSpid:/{print $NF}' "/proc/$hp/status" 2>/dev/null) || return 1
  uid=$(sudo -n awk '/^Uid:/{print $2,$3,$4,$5}' "/proc/$hp/status" 2>/dev/null) || return 1
  [[ $nspid = 1 && $uid = '100 100 100 100' ]] || return 1
  actual=$(docker_exec_state "$cid") || return 1
  case "$actual" in final_named|final_other|final_comm_unreadable) ;; *) return 1;; esac
  target=$(sudo -n readlink -- "/proc/$hp/fd/$fd" 2>/dev/null) || return 1
  [[ $target = "socket:[$ino]" ]] || return 1
}
inspect_tcp_listeners(){
  local raw parsed kind port owner fd ino extra db_seen=false
  tcp_listener_class=inspection_failed; no_tcp=false; no_app_tcp=false
  dns_only=false; dns_owner_verified=false; dns_nat_verified=false; listener_signature=''; db_private_listener=false
  raw=$(sudo -n nsenter -t "$pid" -n ss -H -lntpe 2>/dev/null) || return 1
  tcp_listener_class=unexpected
  parsed=$(printf '%s\n' "$raw" | python3 -c '
import re,sys
ip=sys.argv[1]; hp=sys.argv[2]; seen=set(); out=[]
for row in sys.stdin.read().splitlines():
 m=re.fullmatch(r"LISTEN\s+[0-9]+\s+[0-9]+\s+([0-9.]+):([1-9][0-9]{0,4})\s+0[.]0[.]0[.]0:\*\s+users:\(\(\"([^\"\r\n]+)\",pid=([1-9][0-9]*),fd=([0-9]+)\)\)\s+(.+)",row.strip())
 if not m or not 1<=int(m[2])<=65535: sys.exit(1)
 addr,port,comm,owner,fd,tail=m.groups()
 inos=re.findall(r"(?:^|\s)ino:([1-9][0-9]*)(?=\s|$)",tail)
 if len(inos)!=1 or len(re.findall(r"(?:^|\s)ino:",tail))!=1 or "users:" in tail: sys.exit(1)
 if addr==ip and port=="5432" and owner==hp: k="db"
 elif addr=="127.0.0.11" and comm=="dockerd": k="dns"
 else: sys.exit(1)
 if k in seen: sys.exit(1)
 seen.add(k); out.append((k,port,owner,fd,inos[0]))
if seen not in ({"db"},{"db","dns"}): sys.exit(1)
for r in sorted(out): print(*r)
' "$dbip" "$pid" 2>/dev/null) || return 1
  while read -r kind port owner fd ino extra; do
    [[ -z $extra && $port =~ ^[1-9][0-9]{0,4}$ && $owner =~ ^[1-9][0-9]*$ && $fd =~ ^[0-9]+$ && $ino =~ ^[1-9][0-9]*$ ]] || return 1
    case "$kind" in
      db) prove_db_socket "$pid" "$owner" "$fd" "$ino" || return 1; db_seen=true;;
      dns) prove_dns_socket "$pid" tcp "$port" "$owner" "$fd" "$ino" || return 1; dns_owner_verified=true; dns_nat_verified=true;;
      *) return 1;;
    esac
  done <<<"$parsed"
  [[ $db_seen = true ]] || return 1
  listener_signature=$parsed; db_private_listener=true
  if [[ $dns_owner_verified = true ]]; then tcp_listener_class=private_db_and_docker_dns; else tcp_listener_class=private_db_only; fi
}
stage=ready_private_db_tcp
inspect_tcp_listeners
initial_listener_signature=$listener_signature
stage=ready_pidfile_recheck
observed=$(docker_exec_state "$cid"); case "$observed" in final_named|final_other|final_comm_unreadable) ;; *) exit 1;; esac
bounded_exec 5s "$cid" pg_isready -t 2 -q -h /var/run/postgresql -U supabase_admin -d postgres >/dev/null 2>&1
dbread(){ bounded_exec 12s "$cid" psql -XAt -w -h /var/run/postgresql -U supabase_admin -d postgres -v ON_ERROR_STOP=1 -c "$1" 2>/dev/null; }
stage=postgres_version
v=$(dbread 'select current_setting($$server_version_num$$)::int'); [[ $v = 170012 ]]; pg_major=17; pg_version_num=170012
stage=worker_off
v=$(dbread "select current_setting('listen_addresses')='$dbip' and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron')"); [[ $v = t ]]; workers_off=true
# Check exact bytes and server-parsed rules without printing hashes, HBA rows,
# addresses, verifier, or passwords in logs or status. No negative-login probe.
verify_db_auth_config(){
  local value filehash
  hba_ok=false; bootstrap_scram=false; auth_role_identity=false
  stage=db_hba_file_bytes
  filehash=$(bounded_exec 5s "$cid" /bin/sh -ec 'test "$(stat -c %a /tmp/j42a-pg_hba.conf)" = 600; sha256sum /tmp/j42a-pg_hba.conf | cut -d" " -f1' 2>/dev/null) || return 1
  [[ $filehash = "$expected_hba_hash" ]] || return 1
  stage=db_hba_bind_settings
  value=$(dbread "select current_setting('hba_file')='/tmp/j42a-pg_hba.conf' and current_setting('listen_addresses')='$dbip' and current_setting('port')='5432' and current_setting('password_encryption')='scram-sha-256' and current_setting('unix_socket_directories')='/var/run/postgresql'") || return 1
  [[ $value = t ]] || return 1
  stage=db_hba_parsed_rules
  value=$(dbread "select count(*)=7 and bool_and(error is null and file_name='/tmp/j42a-pg_hba.conf' and line_number=rule_number and coalesce(cardinality(options),0)=0) and count(*) filter (where rule_number=1 and type='local' and database=array['all'] and user_name=array['supabase_admin','postgres'] and address is null and netmask is null and auth_method='scram-sha-256')=1 and count(*) filter (where rule_number=2 and type='local' and database=array['all'] and user_name=array['all'] and address is null and netmask is null and auth_method='reject')=1 and count(*) filter (where rule_number=3 and type='host' and database=array['postgres'] and user_name=array['supabase_auth_admin'] and address='$authip' and netmask='255.255.255.255' and auth_method='scram-sha-256')=1 and count(*) filter (where rule_number=4 and type='host' and database=array['postgres'] and user_name=array['authenticator'] and address='$restip' and netmask='255.255.255.255' and auth_method='scram-sha-256')=1 and count(*) filter (where rule_number=5 and type='host' and database=array['postgres'] and user_name=array['supabase_storage_admin'] and address='$storageip' and netmask='255.255.255.255' and auth_method='scram-sha-256')=1 and count(*) filter (where rule_number=6 and type='host' and database=array['all'] and user_name=array['all'] and address='0.0.0.0' and netmask='0.0.0.0' and auth_method='reject')=1 and count(*) filter (where rule_number=7 and type='host' and database=array['all'] and user_name=array['all'] and address='::' and netmask='::' and auth_method='reject')=1 from pg_hba_file_rules") || return 1
  [[ $value = t ]] || return 1
  hba_ok=true
  stage=db_bootstrap_scram
  value=$(dbread "select count(*)=2 and bool_and(rolcanlogin and coalesce(left(rolpassword,14)=('SCRAM-SHA-256'||chr(36)),false)) from pg_authid where rolname in ('supabase_admin','postgres')") || return 1
  # Match the actual PostgreSQL SCRAM verifier format, not password contents.
  [[ $value = t ]] || return 1
  bootstrap_scram=true
  stage=db_auth_role_identity
  value=$(dbread "select count(*)=1 and bool_and(rolcanlogin and not rolsuper and not rolreplication) from pg_roles where rolname='supabase_auth_admin'") || return 1
  [[ $value = t ]] || return 1
  auth_role_identity=true
  # This gate runs before/after service activity; no TCP DB connections may remain.
  stage=db_no_tcp_query
  if ! value=$(dbread "select not exists(select 1 from pg_stat_activity where client_addr is not null)"); then
    stage=db_no_tcp_query_failed
    if [[ ${app_post_active:-false} = true ]]; then app_post_tcp_empty=null; fi
    return 1
  fi
  case "$value" in
    t) if [[ ${app_post_active:-false} = true ]]; then app_post_tcp_empty=true; fi;;
    f) if [[ ${app_post_active:-false} = true ]]; then app_post_tcp_empty=false; fi; stage=db_tcp_connections_present; return 1;;
    *) if [[ ${app_post_active:-false} = true ]]; then app_post_tcp_empty=null; fi; stage=db_no_tcp_query_unexpected; return 1;;
  esac
}
stage=database_auth_config
verify_db_auth_config
stage=base_schema
v=$(dbread "select count(*)=3 and to_regnamespace('extensions') is not null and to_regclass('public.items') is null from pg_roles where rolname in ('anon','authenticated','service_role')"); [[ $v = t ]]; base_roles=true
stage=base_extensions
v=$(dbread "select count(*)=4 from pg_available_extensions where name in ('pgcrypto','vector','pg_cron','pg_net')"); [[ $v = t ]]; extension_packages=true
stage=optional_base_tables
v=$(dbread "select to_regnamespace('auth') is not null, to_regnamespace('storage') is not null, to_regclass('auth.users') is not null, to_regclass('storage.objects') is not null")
[[ $v =~ ^[tf]\|[tf]\|[tf]\|[tf]$ ]]
IFS='|' read -r a s at st <<<"$v"
[[ $a = t ]] && auth_schema=true
[[ $s = t ]] && storage_schema=true
[[ $at = t ]] && auth_table=true
[[ $st = t ]] && storage_table=true
if [[ $auth_table = true ]]; then
  stage=blank_auth_users
  v=$(dbread 'select count(*) from auth.users'); [[ $v = 0 ]]; auth_count=0
fi
stage=final_filter; check_filter
inspect_network final "$cid"
stage=final_network_inode
actual_pid=$(docker inspect -f '{{.State.Pid}}' "$cid"); [[ $actual_pid = "$pid" ]]
actual_inode=$(sudo -n stat -Lc %i "/proc/$pid/ns/net"); [[ $actual_inode = "$probe_inode" ]]
for family in -4 -6; do
  if [[ $family = -4 ]]; then stage=final_ipv4_route; else stage=final_ipv6_route; fi
  routes=$(sudo -n nsenter -t "$pid" -n ip "$family" route show default); [[ -z $routes ]]
done
stage=final_private_db_tcp
inspect_tcp_listeners
[[ $listener_signature = "$initial_listener_signature" ]]
db_isolation_ok=true
stage=db_base_passed

# Mailpit extension begins only after local database, private TCP socket and
# parsed HBA checks passed. The reserved Auth IP remains absent; no app migrations.
# Additional checks cannot make the prior DB-only receipt claim a two-service pass.
stage=db_private_namespace
[[ $auth_schema = true && $auth_table = true && $auth_count = 0 ]]
assert_private_namespace(){
  local container=$1 hp=$2 inode=$3 expected_ip=$4 actual family defaults
  [[ $(docker inspect -f '{{.State.Running}}' "$container") = true ]] || return 1
  [[ $(docker inspect -f '{{.State.Pid}}' "$container") = "$hp" ]] || return 1
  actual=$(sudo -n stat -Lc %i "/proc/$hp/ns/net" 2>/dev/null) || return 1
  [[ $actual = "$inode" && $inode != "$host_inode" ]] || return 1
  for family in -4 -6; do
    defaults=$(sudo -n nsenter -t "$hp" -n ip "$family" route show default 2>/dev/null) || return 1
    [[ -z $defaults ]] || return 1
  done
  sudo -n nsenter -t "$hp" -n ip -j link show 2>/dev/null | python3 -c '
import json,sys
assert {i["ifname"] for i in json.load(sys.stdin)}=={"lo","eth0"}' 2>/dev/null || return 1
  sudo -n nsenter -t "$hp" -n ip -4 -j addr show dev eth0 2>/dev/null | python3 -c '
import json,sys
j=json.load(sys.stdin); assert len(j)==1 and j[0]["ifname"]=="eth0"
a=j[0]["addr_info"]; assert len(a)==1 and a[0]["family"]=="inet" and a[0]["local"]==sys.argv[1] and a[0]["prefixlen"]==29' "$expected_ip" 2>/dev/null || return 1
}
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
host_pid_inode=$(stat -Lc %i /proc/self/ns/pid)
db_pid_inode=$(sudo -n stat -Lc %i "/proc/$pid/ns/pid")
[[ $host_pid_inode =~ ^[0-9]+$ && $db_pid_inode =~ ^[0-9]+$ && $host_pid_inode != "$db_pid_inode" ]]

# Local namespace listener classification for the DB UDP socket and the Mailpit
# TCP/UDP sockets. Each DNS socket must be independently attributed using the
# same exact daemon executable, owner and NAT proof required by J40.
prove_mail_socket(){
  local hp=$1 owner=$2 fd=$3 ino=$4 target ex_inode image_inode
  [[ $hp = "$owner" ]] || return 1
  target=$(sudo -n readlink -- "/proc/$hp/fd/$fd" 2>/dev/null) || return 1
  [[ $target = "socket:[$ino]" ]] || return 1
  ex_inode=$(sudo -n stat -Lc '%d:%i' "/proc/$hp/exe" 2>/dev/null) || return 1
  image_inode=$(sudo -n stat -Lc '%d:%i' "/proc/$hp/root/mailpit" 2>/dev/null) || return 1
  [[ $image_inode =~ ^[0-9]+:[0-9]+$ && $image_inode = "$ex_inode" ]] || return 1
}
# Returns only a private stable signature; no stdout from this function is logged.
inspect_peer_sockets(){
  local hp=$1 mode=$2 proto=$3 expected_ip=$4 raw parsed kind port owner fd ino field
  if [[ $proto = tcp ]]; then
    raw=$(sudo -n nsenter -t "$hp" -n ss -H -lntpe 2>/dev/null) || return 1
  elif [[ $proto = udp ]]; then
    raw=$(sudo -n nsenter -t "$hp" -n ss -H -lnupe 2>/dev/null) || return 1
  else return 1; fi
  parsed=$(printf '%s\n' "$raw" | python3 -c '
import re,sys
mode,proto,ip=sys.argv[1:]
rows=sys.stdin.read().splitlines()
if rows==[""]: rows=[]
seen=set(); result=[]
for row in rows:
 m=re.fullmatch(r"(LISTEN|UNCONN)\s+[0-9]+\s+[0-9]+\s+([0-9.]+):([1-9][0-9]{0,4})\s+0[.]0[.]0[.]0:\*\s+users:\(\(\"(dockerd|mailpit|auth)\",pid=([1-9][0-9]*),fd=([0-9]+)\)\)\s+(.+)",row.strip())
 if not m or not 1<=int(m[3])<=65535: sys.exit(1)
 state,addr,port,comm,pid,fd,tail=m.groups()
 if state!=("LISTEN" if proto=="tcp" else "UNCONN"): sys.exit(1)
 inos=re.findall(r"(?:^|\s)ino:([1-9][0-9]*)(?=\s|$)",tail)
 if len(inos)!=1 or len(re.findall(r"(?:^|\s)ino:",tail))!=1 or "users:" in tail: sys.exit(1)
 if addr=="127.0.0.11" and comm=="dockerd": kind="dns"
 elif mode=="mail" and proto=="tcp" and addr==ip and comm=="mailpit" and port in ("1025","8025"): kind="mail_"+port
 elif mode=="auth" and proto=="tcp" and addr==ip and comm=="auth" and port=="9999": kind="auth_9999"
 else: sys.exit(1)
 if kind in seen: sys.exit(1)
 seen.add(kind); result.append((kind,port,pid,fd,inos[0]))
required={"mail_1025","mail_8025"} if mode=="mail" and proto=="tcp" else ({"auth_9999"} if mode=="auth" and proto=="tcp" else set())
if not required<=seen or seen-required not in (set(),{"dns"}): sys.exit(1)
for r in sorted(result): print(*r)
' "$mode" "$proto" "$expected_ip" 2>/dev/null) || return 1
  if [[ -z $parsed ]]; then printf none; return 0; fi
  while read -r kind port owner fd ino field; do
    [[ -z $field && $port =~ ^[1-9][0-9]{0,4}$ && $owner =~ ^[1-9][0-9]*$ && $fd =~ ^[0-9]+$ && $ino =~ ^[1-9][0-9]*$ ]] || return 1
    case "$kind" in
      dns) prove_dns_socket "$hp" "$proto" "$port" "$owner" "$fd" "$ino" || return 1;;
      mail_1025|mail_8025) prove_mail_socket "$hp" "$owner" "$fd" "$ino" || return 1;;
      auth_9999)
        [[ $hp = "$owner" && $hp = "$apid" ]] || return 1
        [[ $(sudo -n readlink -- "/proc/$hp/fd/$fd" 2>/dev/null) = "socket:[$ino]" ]] || return 1
        verify_auth_inert_identity /usr/local/bin/auth || return 1;;
      *) return 1;;
    esac
  done <<< "$parsed"
  printf '%s' "$parsed"
}
stage=db_udp_listeners
db_udp_signature=$(inspect_peer_sockets "$pid" db udp "$dbip")
db_udp_ok=true

stage=mailpit_prepare
# v1.31.3 source verifies these env keys. No SMTP sends, relay/forward
# credentials, webhook URLs, demo traffic, POP3, or provider calls.
mail_uid=65532; mail_gid=65532
allowed_recipients='^hypou-qa-[a-z0-9-]+@example[.]com$'
mail_env=("MP_DATABASE=/tmp/mailpit.db" "MP_UI_BIND_ADDR=$mailip:8025" "MP_SMTP_BIND_ADDR=$mailip:1025"
  "MP_DISABLE_VERSION_CHECK=true" "MP_SMTP_DISABLE_RDNS=true" "MP_SMTP_ALLOWED_RECIPIENTS=$allowed_recipients"
  "MP_SMTP_RELAY_ALL=false" "MP_MAX_MESSAGES=20" "MP_MAX_MESSAGE_SIZE=1" "MP_QUIET=true")
mailopts=()
for e in "${mail_env[@]}"; do mailopts+=(--env "$e"); done
[[ -z $(docker ps -aq --filter "name=^/${mname}$") ]]
mid=$(docker create --pull never --platform linux/amd64 --name "$mname" --label "hypou.probe=$mark" \
  --network "$net" --ip "$mailip" --dns 127.0.0.1 --cap-drop ALL --security-opt no-new-privileges --read-only \
  --user "$mail_uid:$mail_gid" --ipc private --cgroupns private --init=false --pids-limit 64 --memory 256m \
  --no-healthcheck --log-driver none --tmpfs "/tmp:rw,noexec,nosuid,nodev,size=32m,uid=$mail_uid,gid=$mail_gid,mode=0700" \
  "${mailopts[@]}" --entrypoint /mailpit "$mailpin")
[[ $mid =~ ^[a-f0-9]{64}$ && $mid != "$cid" ]]
inspect_mail_config(){
  docker inspect "$mid" | python3 -c '
import json,sys
o=json.load(sys.stdin)[0]; c=o["Config"]; h=o["HostConfig"]; running=o["State"]["Running"]
assert o["Image"]==sys.argv[1] and c["Entrypoint"]==["/mailpit"] and not c.get("Cmd"),"mail_image_cmd"
assert c["User"]=="65532:65532" and c["Healthcheck"]["Test"]==["NONE"] and h["LogConfig"]["Type"]=="none","mail_user_health_log"
assert h["NetworkMode"]==sys.argv[2] and set(o["NetworkSettings"]["Networks"])=={sys.argv[2]},"mail_one_network"
n=o["NetworkSettings"]["Networks"][sys.argv[2]]
assert n["IPAMConfig"]["IPv4Address"]==sys.argv[3],"mail_requested_ip"
if running: assert n["IPAddress"]==sys.argv[3],"mail_active_ip"
assert c["Labels"]["hypou.probe"]==sys.argv[4],"mail_owner"
assert not h["Privileged"] and not h.get("CapAdd") and h["CapDrop"]==["ALL"] and h["ReadonlyRootfs"],"mail_caps_rootfs"
assert h["IpcMode"]=="private" and h["CgroupnsMode"]=="private" and not h["PidMode"] and h.get("Init") is False,"mail_namespaces"
assert not h.get("Devices") and not h.get("DeviceRequests") and not h.get("Binds") and not h.get("VolumesFrom"),"mail_no_devices_binds"
assert not h.get("PortBindings") and not h.get("PublishAllPorts") and not h.get("ExtraHosts"),"mail_no_published_ports"
assert h["Dns"]==["127.0.0.1"] and h["SecurityOpt"] in (["no-new-privileges"],["no-new-privileges=true"]),"mail_dns_privileges"
assert all(not v for v in (o["NetworkSettings"].get("Ports") or {}).values()),"mail_no_ports"
assert all(m["Type"]=="tmpfs" and m["Destination"]=="/tmp" for m in o.get("Mounts",[])),"mail_only_tmpfs"
assert set(h.get("Tmpfs") or {})=={"/tmp"} and {"noexec","nosuid","nodev","size=32m","uid=65532","gid=65532","mode=0700"}<=set(h["Tmpfs"]["/tmp"].split(",")),"mail_tmpfs_exact"
assert h["PidsLimit"]==64 and h["Memory"]==268435456,"mail_limits"
orig=json.load(open(sys.argv[5]))[0]["Config"].get("Env",[])
raw=c["Env"]; keys=[v.split("=",1)[0] for v in raw]; assert len(keys)==len(set(keys)),"mail_env_unique"
expected=dict(v.split("=",1) for v in orig+sys.argv[6:])
assert dict(v.split("=",1) for v in raw)==expected,"mail_env_exact"
' "$mailimageid" "$net" "$mailip" "$mark" "$w/mail-image.json" "${mail_env[@]}" 2>/dev/null
}
stage=mailpit_pre_config
inspect_mail_config
[[ $(docker inspect -f '{{.State.Running}}' "$mid") = false ]]
stage=mailpit_pre_filter; check_filter
inspect_network mail_pre "$cid"
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
stage=mailpit_start
docker start "$mid" >/dev/null 2>&1; mail_started=true
stage=mailpit_post_config
inspect_mail_config; mail_config_ok=true
stage=mailpit_post_filter; check_filter
inspect_network mail_post "$cid" "$mid"
stage=mailpit_namespace
mpid=$(docker inspect -f '{{.State.Pid}}' "$mid"); [[ $mpid =~ ^[1-9][0-9]*$ && $mpid != "$pid" ]]
mail_inode=$(sudo -n stat -Lc %i "/proc/$mpid/ns/net"); [[ $mail_inode =~ ^[0-9]+$ && $mail_inode != "$probe_inode" && $mail_inode != "$host_inode" ]]
mail_pid_inode=$(sudo -n stat -Lc %i "/proc/$mpid/ns/pid"); [[ $mail_pid_inode =~ ^[0-9]+$ && $mail_pid_inode != "$db_pid_inode" && $mail_pid_inode != "$host_pid_inode" ]]
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
stage=network_members_private_ips
verify_members(){
  docker network inspect "$netid" | python3 -c '
import json,sys
m=json.load(sys.stdin)[0]["Containers"]
assert set(m)=={sys.argv[1],sys.argv[2]}
a,b=m[sys.argv[1]],m[sys.argv[2]]
assert (a["Name"],a["IPv4Address"])==(sys.argv[3],sys.argv[4]+"/29")
assert (b["Name"],b["IPv4Address"])==(sys.argv[5],sys.argv[6]+"/29")
assert not a["IPv6Address"] and not b["IPv6Address"]
' "$cid" "$mid" "$cname" "$dbip" "$mname" "$mailip" 2>/dev/null
}
verify_members; two_members=true
# Give local SQLite/daemon setup a small bounded startup interval. A missing
# or unexpected listener causes HOLD; no broad bind or extra permissions.
sleep 3
stage=mailpit_tcp_udp_listeners
mail_tcp_signature=$(inspect_peer_sockets "$mpid" mail tcp "$mailip")
mail_udp_signature=$(inspect_peer_sockets "$mpid" mail udp "$mailip")
mail_sockets_ok=true
stage=db_listener_recheck_after_mailpit
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$pid" db udp "$dbip") = "$db_udp_signature" ]]
# Only two read-only local HTTP paths, strict status, numeric address, no
# proxy or redirect, no SMTP or Mailpit send API, no external DNS lookup.
peer_get(){
  local which=$1
  [[ $which = health || $which = empty ]] || return 1
  check_filter || return 1
  inspect_network_meta "$cid" "$mid" || return 1
  verify_members || return 1
  assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip" || return 1
  assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip" || return 1
  timeout 6s sudo -n nsenter -t "$pid" -n env -i PATH=/usr/bin:/bin python3 -c '
import http.client,ipaddress,json,sys
host=sys.argv[1]; assert ipaddress.ip_address(host).version==4
which=sys.argv[2]
p="/readyz" if which=="health" else "/api/v1/messages?start=0&limit=1"
c=http.client.HTTPConnection(host,8025,timeout=3)
try:
 c.request("GET",p,headers={"Accept":"application/json","Connection":"close"})
 r=c.getresponse(); assert r.status==200
 data=r.read(4097); assert len(data)<=4096
 if which=="empty":
  j=json.loads(data)
  for k in ("total","unread","count","messages_count","messages_unread","start"):
   assert type(j[k]) is int and j[k]==0
  assert j["messages"]==[]
finally: c.close()
' "$mailip" "$which" >/dev/null 2>&1
}
stage=mailpit_readiness
for _ in {1..3}; do
  if peer_get health; then mail_ready=true; cross_peer_http=true; break; fi
  sleep 1
done
[[ $mail_ready = true ]]
stage=mailpit_empty_queue
peer_get empty
mail_count=0
stage=final_two_member_network
check_filter; inspect_network two_final "$cid" "$mid"; verify_members
inspect_config; inspect_mail_config
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
stage=final_two_member_listeners
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$pid" db udp "$dbip") = "$db_udp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail udp "$mailip") = "$mail_udp_signature" ]]
stage=final_db_socket_and_worker_off
observed=$(docker_exec_state "$cid"); case "$observed" in final_named|final_other|final_comm_unreadable) ;; *) exit 1;; esac
bounded_exec 5s "$cid" pg_isready -t 2 -q -h /var/run/postgresql -U supabase_admin -d postgres >/dev/null 2>&1
v=$(dbread "select current_setting('listen_addresses')='$dbip' and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron')"); [[ $v = t ]]
if [[ $auth_table = true ]]; then v=$(dbread 'select count(*) from auth.users'); [[ $v = 0 ]]; fi
stage=final_db_auth_config
verify_db_auth_config
stage=final_mailpit_empty_queue
mail_count=null
peer_get empty
mail_count=0
two_service_isolation_ok=true

# Only after J42A's complete two-member checks may the third inert container exist.
stage=auth_role_password_prepare
role_fingerprint(){
  dbread "select md5((select (to_jsonb(r)-'rolpassword')::text from pg_authid r where rolname='supabase_auth_admin') || coalesce((select jsonb_agg(to_jsonb(m) order by roleid,member,grantor)::text from pg_auth_members m where roleid=(select oid from pg_roles where rolname='supabase_auth_admin') or member=(select oid from pg_roles where rolname='supabase_auth_admin')),'[]'))"
}
role_before=$(role_fingerprint); [[ $role_before =~ ^[a-f0-9]{32}$ ]]
secret=$(openssl rand -hex 32); jwt=$(openssl rand -hex 32)
[[ $secret =~ ^[a-f0-9]{64}$ && $jwt =~ ^[a-f0-9]{64}$ && $secret != "$jwt" ]]
# PostgreSQL psql's password command obtains both prompts through stdin with no TTY.
# It sends an encrypted password rather than plaintext SQL.
printf '%s\n%s\n' "$secret" "$secret" | bounded_exec 12s -i "$cid" psql -X -w -h /var/run/postgresql -U supabase_admin -d postgres -v ON_ERROR_STOP=1 -c '\password supabase_auth_admin' > /dev/null 2>&1
v=$(dbread "select count(*)=1 and bool_and(rolcanlogin and not rolsuper and not rolreplication and coalesce(left(rolpassword,14)=('SCRAM-SHA-256'||chr(36)),false)) from pg_authid where rolname='supabase_auth_admin'")
[[ $v = t ]]; auth_role_password=true
[[ $(role_fingerprint) = "$role_before" ]]; auth_role_same=true
stage=auth_env_prepare
{
  printf '%s\n' "GOTRUE_API_HOST=$authip" 'GOTRUE_API_PORT=9999' "API_EXTERNAL_URL=http://$authip:9999" "GOTRUE_SITE_URL=http://$authip:9999"
  printf '%s\n' 'GOTRUE_DB_DRIVER=postgres' "GOTRUE_DB_DATABASE_URL=postgres://supabase_auth_admin:$secret@$dbip:5432/postgres?sslmode=disable" 'GOTRUE_DB_MAX_POOL_SIZE=2' 'GOTRUE_DB_MAX_IDLE_POOL_SIZE=1'
  printf '%s\n' "GOTRUE_JWT_SECRET=$jwt" 'GOTRUE_JWT_ADMIN_ROLES=service_role' 'GOTRUE_JWT_AUD=authenticated' 'GOTRUE_JWT_DEFAULT_GROUP_NAME=authenticated' 'GOTRUE_JWT_EXP=300' "GOTRUE_JWT_ISSUER=http://$authip:9999"
  printf '%s\n' 'GOTRUE_DISABLE_SIGNUP=true' 'GOTRUE_CUSTOM_OAUTH_ENABLED=false' 'GOTRUE_OAUTH_SERVER_ENABLED=false' 'GOTRUE_EXTERNAL_EMAIL_ENABLED=false' 'GOTRUE_EXTERNAL_PHONE_ENABLED=false' 'GOTRUE_EXTERNAL_ANONYMOUS_USERS_ENABLED=false' 'GOTRUE_MAILER_AUTOCONFIRM=false' 'GOTRUE_SMS_AUTOCONFIRM=false' 'GOTRUE_MAILER_TEMPLATE_RELOADING_ENABLED=false' 'GOTRUE_MAILER_ALLOW_UNVERIFIED_EMAIL_SIGN_INS=false' 'GOTRUE_MAILER_EMAIL_BACKGROUND_SENDING=false' 'GOTRUE_MAILER_EMAIL_VALIDATION_EXTENDED=false' 'GOTRUE_METRICS_ENABLED=false' 'GOTRUE_TRACING_ENABLED=false' 'GOTRUE_PROFILER_ENABLED=false' 'GOTRUE_DB_CLEANUP_ENABLED=false'
} >"$w/auth.env"
unset secret jwt
# Compare the complete environment privately against known exact image defaults plus
# the generated settings. Only a digest is retained, never emitted.
auth_env_digest=$(python3 - "$w/auth-image.json" "$w/auth.env" <<'PY'
import hashlib,json,sys
base_pairs=[v.split('=',1) for v in json.load(open(sys.argv[1]))[0]['Config']['Env']]
extra_pairs=[v.rstrip('\n').split('=',1) for v in open(sys.argv[2])]
assert all(len(x)==2 for x in base_pairs+extra_pairs)
base=dict(base_pairs); extra=dict(extra_pairs)
assert len(base)==len(base_pairs) and len(extra)==len(extra_pairs)
assert not base.keys() & extra.keys()
print(hashlib.sha256(json.dumps(base|extra,sort_keys=True,separators=(',',':')).encode()).hexdigest())
PY
)
stage=auth_create
aid=$(docker create --pull never --platform linux/amd64 --name "$aname" --label "hypou.probe=$mark" \
  --network "$net" --ip "$authip" --dns 127.0.0.1 --cap-drop ALL --security-opt no-new-privileges --read-only \
  --user 1000:1000 --ipc private --cgroupns private --init=false --pids-limit 64 --memory 512m --no-healthcheck --log-driver none \
  --tmpfs /tmp:rw,noexec,nosuid,nodev,size=16m,uid=1000,gid=1000,mode=0700 \
  --env-file "$w/auth.env" --entrypoint /bin/sleep "$authpin" 600)
[[ $aid =~ ^[a-f0-9]{64}$ ]]
rm -- "$w/auth.env"
inspect_auth_config(){
  docker inspect "$aid" | python3 -c '
import hashlib,json,sys
o=json.load(sys.stdin)[0]; h=o["HostConfig"]; c=o["Config"]; n=sys.argv[2]
assert o["Image"]==sys.argv[1] and c["User"]=="1000:1000"
if sys.argv[8]=="migrate": assert c["Entrypoint"]==["/bin/sleep"] and c["Cmd"]==["600"]
else:
 assert sys.argv[8]=="runtime" and c["Entrypoint"]==["/bin/sh"] and c["Cmd"]==["-ec",sys.argv[9]]
assert o["Name"]=="/"+sys.argv[5] and c["Labels"]["hypou.probe"]==sys.argv[6] and o["Id"]==sys.argv[7]
assert h["Memory"]==536870912 and h["PidsLimit"]==64
assert h["NetworkMode"]==n and set(o["NetworkSettings"]["Networks"])=={n}
r=o["NetworkSettings"]["Networks"][n]; assert r["IPAMConfig"]["IPv4Address"]==sys.argv[3]
if o["State"]["Running"]: assert r["IPAddress"]==sys.argv[3] and not r["GlobalIPv6Address"]
assert not h["Privileged"] and not h.get("CapAdd") and h["CapDrop"]==["ALL"] and h["ReadonlyRootfs"]
assert h["IpcMode"]=="private" and h["CgroupnsMode"]=="private" and not h["PidMode"] and h.get("Init") is False
assert not h.get("Devices") and not h.get("DeviceRequests") and not h.get("Binds") and not h.get("VolumesFrom")
assert not h.get("PortBindings") and not h.get("PublishAllPorts") and not h.get("ExtraHosts")
assert h["Dns"]==["127.0.0.1"] and h["SecurityOpt"] in (["no-new-privileges"],["no-new-privileges=true"])
assert c["Healthcheck"]["Test"]==["NONE"] and h["LogConfig"]["Type"]=="none"
assert all(not v for v in (o["NetworkSettings"].get("Ports") or {}).values())
assert set(h.get("Tmpfs") or {})=={"/tmp"} and all(m["Type"]=="tmpfs" and m["Destination"]=="/tmp" for m in o.get("Mounts",[]))
opts=h["Tmpfs"]["/tmp"].split(","); assert len(opts)==len(set(opts))
assert set(opts)=={"rw","nosuid","nodev","noexec","size=16m","uid=1000","gid=1000","mode=0700"}
pairs=[x.split("=",1) for x in c["Env"]]; assert all(len(x)==2 for x in pairs)
e=dict(pairs); assert len(e)==len(pairs)
assert hashlib.sha256(json.dumps(e,sort_keys=True,separators=(",",":")).encode()).hexdigest()==sys.argv[4]
' "$authimageid" "$net" "$authip" "$auth_env_digest" "$aname" "$mark" "$aid" "$auth_phase" "$auth_gate" 2>/dev/null
}
inspect_auth_config
stage=auth_pre_stopped
[[ $(docker inspect -f '{{.State.Running}}' "$aid") = false ]]
stage=auth_pre_filter
check_filter; inspect_network auth_pre "$cid" "$mid"
stage=auth_start_inert
docker start "$aid" >/dev/null 2>&1
stage=auth_post_config
inspect_auth_config; auth_config_ok=true
apid=$(docker inspect -f '{{.State.Pid}}' "$aid")
[[ $apid =~ ^[1-9][0-9]*$ && $apid != "$pid" && $apid != "$mpid" ]]
auth_inode=$(sudo -n stat -Lc %i "/proc/$apid/ns/net")
auth_pid_inode=$(sudo -n stat -Lc %i "/proc/$apid/ns/pid")
[[ $auth_inode =~ ^[0-9]+$ && $auth_inode != "$probe_inode" && $auth_inode != "$mail_inode" && $auth_inode != "$host_inode" ]]
[[ $auth_pid_inode =~ ^[0-9]+$ && $auth_pid_inode != "$host_pid_inode" && $auth_pid_inode != "$db_pid_inode" && $auth_pid_inode != "$mail_pid_inode" ]]
verify_three_members(){
  docker network inspect "$netid" | python3 -c '
import json,sys
m=json.load(sys.stdin)[0]["Containers"]
assert set(m)==set(sys.argv[1::3])
for i,n,ip in zip(sys.argv[1::3],sys.argv[2::3],sys.argv[3::3]):
 a=m[i]; assert (a["Name"],a["IPv4Address"])==(n,ip+"/29") and not a["IPv6Address"]
' "$cid" "$cname" "$dbip" "$mid" "$mname" "$mailip" "$aid" "$aname" "$authip" 2>/dev/null
}
stage=auth_three_member_network
check_filter; inspect_network auth_post "$cid" "$mid" "$aid"; verify_three_members
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip"
auth_three_members=true
# Alpine sleep may be an absolute BusyBox symlink. Resolving it via the
# host's /proc/<pid>/root/bin/sleep can escape that mount context during
# symlink traversal. Compare it inside the already verified private container,
# then independently match the host's actual PID executable inode.
verify_auth_inert_identity(){
  local inside host expected=${1:-/bin/sleep}
  [[ $expected = /bin/sleep || $expected = /bin/sh || $expected = /usr/local/bin/auth ]] || return 1
  stage=auth_inert_container_exe_read
  inside=$(bounded_exec 5s "$aid" /bin/sh -ec '
    a=$(stat -Lc "%d:%i" /proc/1/exe) || exit 1
    b=$(stat -Lc "%d:%i" "$1") || exit 1
    printf "%s %s" "$a" "$b"
  ' -- "$expected" 2>/dev/null) || return 1
  stage=auth_inert_container_exe_match
  [[ $inside =~ ^([0-9]+:[1-9][0-9]*)[[:space:]]([0-9]+:[1-9][0-9]*)$ ]] || return 1
  local proc_exe=${BASH_REMATCH[1]} sleep_exe=${BASH_REMATCH[2]}
  [[ $proc_exe = "$sleep_exe" ]] || return 1
  stage=auth_inert_host_exe_read
  host=$(sudo -n stat -Lc '%d:%i' "/proc/$apid/exe" 2>/dev/null) || return 1
  stage=auth_inert_host_exe_match
  [[ $host =~ ^[0-9]+:[1-9][0-9]*$ && $host = "$proc_exe" ]] || return 1
  stage=auth_inert_container_uid
  bounded_exec 5s "$aid" /bin/sh -ec '
    test "$(id -u)" = 1000
    awk '"'"'/^Uid:/{if($2==1000 && $3==1000 && $4==1000 && $5==1000)ok++} END{exit !(ok==1)}'"'"' /proc/1/status
  ' >/dev/null 2>&1 || return 1
  stage=auth_inert_host_uid
  sudo -n awk '/^Uid:/{if($2==1000 && $3==1000 && $4==1000 && $5==1000)ok++} END{exit !(ok==1)}' "/proc/$apid/status" >/dev/null 2>&1 || return 1
  stage=auth_inert_namespace_recheck
  assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip" || return 1
  [[ $(sudo -n stat -Lc %i "/proc/$apid/ns/pid" 2>/dev/null) = "$auth_pid_inode" ]] || return 1
}
verify_auth_inert_identity
stage=auth_inert_listener_check
auth_tcp_signature=$(inspect_peer_sockets "$apid" db tcp "$authip")
auth_udp_signature=$(inspect_peer_sockets "$apid" db udp "$authip")
# Install namespace-only default deny after ownership checks; no traffic permitted
# apart from PostgreSQL on its verified private address. No host firewall changes.
stage=auth_egress_restrict
sudo -n nsenter -t "$apid" -n iptables -w 4 -I OUTPUT 1 -m comment --comment "$mark" -j DROP >/dev/null
sudo -n nsenter -t "$apid" -n iptables -w 4 -I OUTPUT 1 -p tcp -d "$dbip/32" --dport 5432 -m comment --comment "$mark" -j ACCEPT >/dev/null
sudo -n nsenter -t "$apid" -n ip6tables -w 4 -I OUTPUT 1 -m comment --comment "$mark" -j DROP >/dev/null
verify_auth_egress(){
  local a b
  a=$(sudo -n nsenter -t "$apid" -n iptables -w 4 -S OUTPUT | grep '^-A ' | head -2) || return 1
  b=$(sudo -n nsenter -t "$apid" -n ip6tables -w 4 -S OUTPUT | grep '^-A ' | head -1) || return 1
  [[ "$a" = "-A OUTPUT -d $dbip/32 -p tcp -m tcp --dport 5432 -m comment --comment $mark -j ACCEPT"$'\n'"-A OUTPUT -m comment --comment $mark -j DROP" ]] || return 1
  [[ "$b" = "-A OUTPUT -m comment --comment $mark -j DROP" ]]
}
verify_auth_egress; auth_egress_ok=true
stage=auth_migrate_preflight
check_filter; inspect_network auth_migrate_pre "$cid" "$mid" "$aid"; verify_three_members
assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip"
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
verify_auth_egress; inspect_auth_config
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
verify_db_auth_config
stage=auth_platform_migrate
bounded_exec 90s "$aid" /usr/local/bin/auth migrate >/dev/null 2>&1
auth_migrated=true
stage=auth_migration_history
v=$(dbread "select count(*)>0 and max(version)='20261116120000' and count(*) filter(where version='20261116120000')=1 and count(*) filter(where version='20261030120000')=1 from auth.schema_migrations")
[[ $v = t ]]; auth_history_ok=true
v=$(dbread "select (select count(*) from auth.users)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.refresh_tokens)=0")
[[ $v = t ]]; auth_empty=true
[[ $(role_fingerprint) = "$role_before" ]]
stage=auth_post_migrate_isolation
check_filter; inspect_network auth_final "$cid" "$mid" "$aid"; verify_three_members
assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip"; verify_auth_egress; inspect_auth_config
[[ $(inspect_peer_sockets "$apid" db tcp "$authip") = "$auth_tcp_signature" ]]
[[ $(inspect_peer_sockets "$apid" db udp "$authip") = "$auth_udp_signature" ]]
stage=auth_runtime_env_recover
# Recover only the exact generated fixture env from the verified owned migrator,
# to a private file, after comparing full env digest; never log raw values.
docker inspect "$aid" | python3 -c '
import hashlib,json,sys
o=json.load(sys.stdin)[0]; assert o["Id"]==sys.argv[1] and o["Config"]["Labels"]["hypou.probe"]==sys.argv[2]
pairs=[v.split("=",1) for v in o["Config"]["Env"]]; assert all(len(x)==2 for x in pairs)
e=dict(pairs); assert len(e)==len(pairs)
assert hashlib.sha256(json.dumps(e,sort_keys=True,separators=(",",":")).encode()).hexdigest()==sys.argv[3]
for k in ("PATH","GOTRUE_DB_MIGRATIONS_PATH"): del e[k]
assert all(chr(10) not in v and chr(13) not in v for v in e.values())
for k,v in sorted(e.items()): print(k+"="+v)
' "$aid" "$mark" "$auth_env_digest" >"$w/auth-runtime.env" 2>/dev/null
stage=auth_history_fingerprint
history_before=$(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by version)::text, '[]')) from auth.schema_migrations m")
[[ $history_before =~ ^[a-f0-9]{32}$ ]]
stage=auth_remove_migrator
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$aid")" = "$mark" ]]
docker rm -fv "$aid" >/dev/null 2>&1
aid=''; auth_removed=true
stage=final_two_member_recheck
check_filter; inspect_network after_auth "$cid" "$mid"; verify_members
inspect_config; inspect_mail_config
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$pid" db udp "$dbip") = "$db_udp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail udp "$mailip") = "$mail_udp_signature" ]]
verify_db_auth_config
v=$(dbread "select current_setting('listen_addresses')='$dbip' and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron') and to_regclass('public.items') is null")
[[ $v = t ]]
stage=final_mailpit_empty_after_auth
mail_count=null; peer_get empty; mail_count=0

# Recreate at the same reserved IP only after verified removal and two-member proof.
stage=rest_role_prerequisite
check_filter; inspect_network rest_role_pre "$cid" "$mid"; verify_members
verify_rest_role(){
  local value
  # Official authenticator LOGIN NOINHERIT, no elevated attributes. Require
  # direct memberships used for PostgREST role switching; no grants issued.
  value=$(dbread "select count(*)=1 and bool_and(rolcanlogin and not rolinherit and not rolsuper and not rolreplication and not rolcreatedb and not rolcreaterole and not rolbypassrls) from pg_roles where rolname='authenticator'") || return 1
  [[ $value = t ]] || return 1
  value=$(dbread "select count(*)=3 and count(distinct r.rolname)=3 and coalesce(bool_and(r.rolname in ('anon','authenticated','service_role') and not m.admin_option and m.set_option and not m.inherit_option),false) from pg_auth_members m join pg_roles r on r.oid=m.roleid where m.member=(select oid from pg_roles where rolname='authenticator')") || return 1
  [[ $value = t ]] || return 1
  value=$(dbread "select not pg_has_role('authenticator','supabase_admin','MEMBER') and not pg_has_role('authenticator','supabase_admin','USAGE')") || return 1
  [[ $value = t ]] || return 1
}
verify_rest_role; rest_role_identity=true
rest_role_fingerprint(){
  dbread "select md5((select (to_jsonb(r)-'rolpassword')::text from pg_authid r where rolname='authenticator') || coalesce((select jsonb_agg(to_jsonb(m) order by roleid,member,grantor)::text from pg_auth_members m where roleid=(select oid from pg_roles where rolname='authenticator') or member=(select oid from pg_roles where rolname='authenticator')),'[]'))"
}
stage=rest_role_fingerprint
rest_role_before=$(rest_role_fingerprint); [[ $rest_role_before =~ ^[a-f0-9]{32}$ ]]
stage=rest_role_scram_password
rest_secret=$(openssl rand -hex 32); [[ $rest_secret =~ ^[a-f0-9]{64}$ ]]
printf '%s\n%s\n' "$rest_secret" "$rest_secret" | bounded_exec 12s -i "$cid" psql -X -w -h /var/run/postgresql -U supabase_admin -d postgres -v ON_ERROR_STOP=1 -c '\password authenticator' >/dev/null 2>&1
# Reuse the private fixture JWT from the verified Auth environment, never a
# production key; do not put secrets in process arguments.
rest_jwt=$(awk -F= '/^GOTRUE_JWT_SECRET=/{print $2}' "$w/auth-runtime.env")
[[ $rest_jwt =~ ^[a-f0-9]{64}$ && $rest_secret != "$rest_jwt" ]]
{
  printf '%s\n' 'PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin' "PGRST_DB_URI=postgres://authenticator:$rest_secret@$dbip:5432/postgres?sslmode=disable" 'PGRST_DB_SCHEMAS=public' 'PGRST_DB_EXTRA_SEARCH_PATH=extensions' 'PGRST_DB_ANON_ROLE=anon'
  printf '%s\n' 'PGRST_DB_POOL=2' 'PGRST_DB_POOL_ACQUISITION_TIMEOUT=5' 'PGRST_DB_MAX_ROWS=20' 'PGRST_DB_CONFIG=false' 'PGRST_DB_CHANNEL_ENABLED=false' 'PGRST_OPENAPI_MODE=disabled'
  printf '%s\n' "PGRST_JWT_SECRET=$rest_jwt" 'PGRST_JWT_AUD=authenticated' 'PGRST_JWT_ROLE_CLAIM_KEY=$.role'
  printf '%s\n' "PGRST_SERVER_HOST=$restip" 'PGRST_SERVER_PORT=3000' 'PGRST_ADMIN_SERVER_HOST=127.0.0.1' 'PGRST_ADMIN_SERVER_PORT=3001'
} >"$w/rest.env"
unset rest_secret rest_jwt
rest_env_digest=$(python3 -c 'import json,hashlib,sys; pairs=[l.rstrip(chr(10)).split("=",1) for l in open(sys.argv[1])]; e=dict(pairs); assert len(e)==len(pairs); print(hashlib.sha256(json.dumps(e,sort_keys=True,separators=(",",":")).encode()).hexdigest())' "$w/rest.env")
v=$(dbread "select count(*)=1 and bool_and(rolcanlogin and not rolinherit and not rolsuper and not rolreplication and coalesce(left(rolpassword,14)=('SCRAM-SHA-256'||chr(36)),false)) from pg_authid where rolname='authenticator'")
[[ $v = t ]]; rest_role_scram=true
verify_rest_role
[[ $(rest_role_fingerprint) = "$rest_role_before" ]]; rest_role_same=true

stage=storage_role_prerequisite
check_filter; inspect_network storage_role_pre "$cid" "$mid"; verify_members
verify_storage_role(){
  local value
  # Exact pinned stock role: CREATE USER ... NOINHERIT CREATEROLE LOGIN
  # NOREPLICATION. CREATEROLE is intentional; do not add or remove privileges.
  value=$(dbread "select count(*)=1 and bool_and(rolcanlogin and not rolinherit and not rolsuper and not rolreplication and not rolcreatedb and rolcreaterole and not rolbypassrls) from pg_roles where rolname='supabase_storage_admin'") || return 1
  [[ $value = t ]] || return 1
  # Official pinned z_17_roles.out and subsequent migration: the sole direct
  # outgoing role membership is authenticator, not the historical direct JWT roles.
  value=$(dbread "select count(*)=1 and coalesce(bool_and(r.rolname='authenticator' and not m.admin_option and m.set_option and not m.inherit_option),false) from pg_auth_members m join pg_roles r on r.oid=m.roleid where m.member=(select oid from pg_roles where rolname='supabase_storage_admin')") || return 1
  [[ $value = t ]] || return 1
  value=$(dbread "select not pg_has_role('supabase_storage_admin','supabase_admin','MEMBER') and not pg_has_role('supabase_storage_admin','supabase_admin','USAGE') and not pg_has_role('supabase_storage_admin','postgres','MEMBER')") || return 1
  [[ $value = t ]]
}
verify_storage_role; storage_role_identity=true
storage_role_fingerprint(){
  dbread "select md5((select (to_jsonb(r)-'rolpassword')::text from pg_authid r where rolname='supabase_storage_admin') || coalesce((select jsonb_agg(to_jsonb(m) order by roleid,member,grantor)::text from pg_auth_members m where roleid=(select oid from pg_roles where rolname='supabase_storage_admin') or member=(select oid from pg_roles where rolname='supabase_storage_admin')),'[]'))"
}
stage=storage_role_fingerprint
storage_role_before=$(storage_role_fingerprint); [[ $storage_role_before =~ ^[a-f0-9]{32}$ ]]
stage=storage_role_scram_password
storage_secret=$(openssl rand -hex 32); [[ $storage_secret =~ ^[a-f0-9]{64}$ ]]
printf '%s\n%s\n' "$storage_secret" "$storage_secret" | bounded_exec 12s -i "$cid" psql -X -w -h /var/run/postgresql -U supabase_admin -d postgres -v ON_ERROR_STOP=1 -c '\password supabase_storage_admin' >/dev/null 2>&1
# Generate only local HS256 fixture keys from the same verified ephemeral
# Auth secret. Stream config privately; no secret in process args or logs.
{
 printf '%s\n' "DATABASE_URL=postgres://supabase_storage_admin:$storage_secret@$dbip:5432/postgres?sslmode=disable"
 python3 -c '
import base64,hashlib,hmac,json,re,sys,time
lines=[l.rstrip(chr(10)).split("=",1) for l in open(sys.argv[1])]
e=dict(lines); assert len(e)==len(lines)
secret=e["GOTRUE_JWT_SECRET"]; assert re.fullmatch("[a-f0-9]{64}",secret)
def enc(b):return base64.urlsafe_b64encode(b).rstrip(b"=").decode()
def jwt(role):
 now=int(time.time())
 h=enc(json.dumps({"alg":"HS256","typ":"JWT"},separators=(",",":")).encode())
 p=enc(json.dumps({"role":role,"aud":"authenticated","iss":e["GOTRUE_JWT_ISSUER"],"iat":now,"exp":now+900},separators=(",",":")).encode())
 return h+"."+p+"."+enc(hmac.new(secret.encode(),(h+"."+p).encode(),hashlib.sha256).digest())
print("AUTH_JWT_SECRET="+secret)
print("ANON_KEY="+jwt("anon"))
print("SERVICE_KEY="+jwt("service_role"))
' "$w/auth-runtime.env"
 printf '%s\n' 'AUTH_JWT_ALGORITHM=HS256' 'DB_INSTALL_ROLES=false' 'DB_MIGRATIONS_FREEZE_AT=' 'DB_ALLOW_MIGRATION_REFRESH=false' 'VECTOR_STORE_MIGRATIONS_ENABLED=false' 'VECTOR_ENABLED=false'
 printf '%s\n' "SERVER_HOST=$storageip" 'SERVER_PORT=5000' 'MULTI_TENANT=false' 'TENANT_ID=stub' 'STORAGE_BACKEND=file' 'STORAGE_FILE_BACKEND_PATH=/mnt' 'STORAGE_S3_REGION=local' 'STORAGE_S3_BUCKET=stub'
 printf '%s\n' 'FILE_SIZE_LIMIT=1048576' 'UPLOAD_FILE_SIZE_LIMIT=1048576' 'UPLOAD_FILE_SIZE_LIMIT_STANDARD=1048576'
 printf '%s\n' 'DATABASE_MAX_CONNECTIONS=2' 'WEBHOOKS_ENABLED=false' 'PG_QUEUE_ENABLE=false' 'PG_QUEUE_WORKERS_ENABLE=false' 'QUEUE_ADAPTER=pgboss' 'S3_PROTOCOL_ENABLED=false' 'IMAGE_TRANSFORMATION_ENABLED=false' 'STORAGE_LIFECYCLE_PAUSED=true' 'TUS_LOCK_TYPE=postgres' 'ICEBERG_ENABLED=false' 'STORAGE_VERSIONING_ENABLED=false' 'CDN_ACTIVE_PURGE_ENABLED=false' 'LOGFLARE_ENABLED=false'
 printf '%s\n' 'TRACING_ENABLED=false' 'OTEL_METRICS_ENABLED=false' 'PROMETHEUS_METRICS_ENABLED=false' 'PROFILING_AUTOMATIC_ENABLED=false' 'EXPOSE_DOCS=false' 'WORKERS_NUM=1'
} >"$w/storage.env"
unset storage_secret
storage_env_digest=$(python3 -c 'import json,hashlib,sys; p=[x.split("=",1) for x in json.load(open(sys.argv[1]))[0]["Config"]["Env"]]; q=[x.rstrip(chr(10)).split("=",1) for x in open(sys.argv[2])]; a=dict(p); b=dict(q); assert len(a)==len(p) and len(b)==len(q) and not a.keys()&b.keys(); print(hashlib.sha256(json.dumps(a|b,sort_keys=True,separators=(",",":")).encode()).hexdigest())' "$w/storage-image.json" "$w/storage.env")
v=$(dbread "select count(*)=1 and bool_and(rolcanlogin and not rolinherit and not rolsuper and not rolreplication and coalesce(left(rolpassword,14)=('SCRAM-SHA-256'||chr(36)),false)) from pg_authid where rolname='supabase_storage_admin'")
[[ $v = t ]]; storage_role_scram=true
verify_storage_role
[[ $(storage_role_fingerprint) = "$storage_role_before" ]]; storage_role_same=true

stage=auth_runtime_create
auth_phase=runtime
auth_gate='
umask 077
for _ in $(seq 1 120); do
  if [ -f /tmp/hypou-auth-release ]; then
    [ "$(cat /tmp/hypou-auth-release)" = ready ] || exit 1
    rm /tmp/hypou-auth-release
    exec /usr/local/bin/auth serve
  fi
  sleep 1
done
exit 1'
aid=$(docker create --pull never --platform linux/amd64 --name "$aname" --label "hypou.probe=$mark" \
  --network "$net" --ip "$authip" --dns 127.0.0.1 --cap-drop ALL --security-opt no-new-privileges --read-only \
  --user 1000:1000 --ipc private --cgroupns private --init=false --pids-limit 64 --memory 512m --no-healthcheck --log-driver none \
  --tmpfs /tmp:rw,noexec,nosuid,nodev,size=16m,uid=1000,gid=1000,mode=0700 \
  --env-file "$w/auth-runtime.env" --entrypoint /bin/sh "$authpin" -ec "$auth_gate")
[[ $aid =~ ^[a-f0-9]{64}$ ]]
rm -- "$w/auth-runtime.env"
inspect_auth_config
[[ $(docker inspect -f '{{.State.Running}}' "$aid") = false ]]
stage=auth_runtime_pre_filter
check_filter; inspect_network runtime_pre "$cid" "$mid"
stage=auth_runtime_inert_start
docker start "$aid" >/dev/null 2>&1
inspect_auth_config; auth_runtime_config=true
apid=$(docker inspect -f '{{.State.Pid}}' "$aid")
[[ $apid =~ ^[1-9][0-9]*$ && $apid != "$pid" && $apid != "$mpid" ]]
auth_inode=$(sudo -n stat -Lc %i "/proc/$apid/ns/net")
auth_pid_inode=$(sudo -n stat -Lc %i "/proc/$apid/ns/pid")
[[ $auth_inode =~ ^[0-9]+$ && $auth_inode != "$probe_inode" && $auth_inode != "$mail_inode" && $auth_inode != "$host_inode" ]]
[[ $auth_pid_inode =~ ^[0-9]+$ && $auth_pid_inode != "$host_pid_inode" && $auth_pid_inode != "$db_pid_inode" && $auth_pid_inode != "$mail_pid_inode" ]]
stage=auth_runtime_gate_identity
check_filter; inspect_network runtime_post "$cid" "$mid" "$aid"; verify_three_members
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip"
verify_auth_inert_identity /bin/sh
bounded_exec 5s "$aid" /bin/sh -ec 'test ! -e /tmp/hypou-auth-release' >/dev/null 2>&1
runtime_inert_tcp=$(inspect_peer_sockets "$apid" db tcp "$authip")
runtime_inert_udp=$(inspect_peer_sockets "$apid" db udp "$authip")
# Namespace-owned TCP rules: service can originate only PostgreSQL; HTTP replies
# only to the verified DB peer's established connection. Ingress only the exact
# Auth health port from DB and established DB replies. No Mailpit/external traffic.
stage=auth_runtime_filters
rt_rule(){
  local bin=$1 op=$2 chain=$3; shift 3
  local args=("$@") n=$# target
  (( n>=3 )) || return 1
  [[ ${args[n-2]} = -j ]] || return 1
  target=${args[n-1]}; [[ $target = ACCEPT || $target = DROP ]] || return 1
  sudo -n nsenter -t "$apid" -n "$bin" -w 4 "$op" "$chain" "${args[@]:0:n-2}" -m comment --comment "$mark" -j "$target" >/dev/null
}
rt_rule iptables -I OUTPUT 1 -j DROP
rt_rule iptables -I OUTPUT 1 -p tcp -s "$authip/32" --sport 9999 -d "$dbip/32" -m conntrack --ctstate ESTABLISHED -j ACCEPT
rt_rule iptables -I OUTPUT 1 -p tcp -s "$authip/32" -d "$dbip/32" --dport 5432 -j ACCEPT
rt_rule iptables -I INPUT 1 -j DROP
rt_rule iptables -I INPUT 1 -p tcp -s "$dbip/32" --sport 5432 -d "$authip/32" -m conntrack --ctstate ESTABLISHED -j ACCEPT
rt_rule iptables -I INPUT 1 -p tcp -s "$dbip/32" -d "$authip/32" --dport 9999 -j ACCEPT
rt_rule ip6tables -I OUTPUT 1 -j DROP
rt_rule ip6tables -I INPUT 1 -j DROP
verify_runtime_filters(){
  # Verify exact ordered prefix without relying on option ordering from -S;
  # canonicalize with shlex and require complete sets of expected flags.
  local chain bin listing
  for bin in iptables ip6tables; do
    for chain in INPUT OUTPUT; do
      listing=$(sudo -n nsenter -t "$apid" -n "$bin" -w 4 -S "$chain" 2>/dev/null) || return 1
      printf '%s\n' "$listing" | python3 -c '
import sys,shlex
bin,chain,db,auth,mark=sys.argv[1:]
rows=[shlex.split(l) for l in sys.stdin if l.startswith("-A ")]
def row(src=None,dst=None,sport=None,dport=None,ct=False,accept=False):
 p=["-A",chain,"-m","comment","--comment",mark,"-j","ACCEPT" if accept else "DROP"]
 if src: p+=["-s",src+"/32"]
 if dst: p+=["-d",dst+"/32"]
 if sport or dport: p+=["-p","tcp","-m","tcp"]
 if sport: p+=["--sport",str(sport)]
 if dport: p+=["--dport",str(dport)]
 if ct:p+=["-m","conntrack","--ctstate","ESTABLISHED"]
 return p
expected=[row()]
if bin=="iptables":
 if chain=="INPUT": expected=[row(db,auth,dport=9999,accept=True),row(db,auth,sport=5432,ct=True,accept=True),row()]
 else: expected=[row(auth,db,dport=5432,accept=True),row(auth,db,sport=9999,ct=True,accept=True),row()]
# Preserve flag-value pairing (not a flat token multiset), allow repeated -m.
def norm(r):
 assert len(r)%2==0
 return sorted(zip(r[::2],r[1::2]))
assert len(rows)>=len(expected) and all(norm(a)==norm(b) for a,b in zip(rows,expected))
' "$bin" "$chain" "$dbip" "$authip" "$mark" 2>/dev/null || return 1
    done
  done
}
verify_runtime_filters
stage=auth_runtime_release_preflight
check_filter; inspect_network runtime_release "$cid" "$mid" "$aid"; verify_three_members
assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip"
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
inspect_auth_config; verify_runtime_filters
verify_auth_inert_identity /bin/sh
[[ $(inspect_peer_sockets "$apid" db tcp "$authip") = "$runtime_inert_tcp" ]]
[[ $(inspect_peer_sockets "$apid" db udp "$authip") = "$runtime_inert_udp" ]]
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
auth_runtime_isolation=true
stage=auth_runtime_release
bounded_exec 5s "$aid" /bin/sh -ec 'umask 077; set -C; printf ready >/tmp/hypou-auth-release.tmp; ln /tmp/hypou-auth-release.tmp /tmp/hypou-auth-release; rm /tmp/hypou-auth-release.tmp' >/dev/null 2>&1
stage=auth_runtime_wait
for _ in {1..30}; do
  if verify_auth_inert_identity /usr/local/bin/auth; then
    auth_runtime_started=true
    if runtime_tcp_signature=$(inspect_peer_sockets "$apid" auth tcp "$authip"); then auth_runtime_listener=true; break; fi
  fi
  sleep 1
done
[[ $auth_runtime_started = true && $auth_runtime_listener = true ]]
runtime_udp_signature=$(inspect_peer_sockets "$apid" auth udp "$authip")
[[ $runtime_udp_signature = "$runtime_inert_udp" ]]
stage=auth_runtime_health_preflight
check_filter; inspect_network runtime_health "$cid" "$mid" "$aid"; verify_three_members
assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip"
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
inspect_auth_config; verify_runtime_filters
[[ $(inspect_peer_sockets "$apid" auth tcp "$authip") = "$runtime_tcp_signature" ]]
stage=auth_runtime_health_get
timeout 6s sudo -n nsenter -t "$pid" -n env -i PATH=/usr/bin:/bin python3 -c '
import http.client,ipaddress,json,sys
host=sys.argv[1]; assert ipaddress.ip_address(host).version==4
c=http.client.HTTPConnection(host,9999,timeout=3)
try:
 c.request("GET","/health",headers={"Accept":"application/json","Connection":"close"})
 r=c.getresponse(); assert r.status==200
 data=r.read(4097); assert len(data)<=4096
 j=json.loads(data); assert j["name"]=="GoTrue" and j["description"]=="GoTrue is a user registration and authentication API"
 assert j["version"] in ("2.200.0","v2.200.0","unspecified","vunspecified")
finally: c.close()
' "$authip" >/dev/null 2>&1
auth_runtime_health=true
stage=auth_runtime_db_connection
v=$(dbread "select count(*)>0 and bool_and(client_addr='$authip'::inet and usename='supabase_auth_admin' and datname='postgres') from pg_stat_activity where client_addr is not null")
[[ $v = t ]]; auth_runtime_db=true
stage=auth_runtime_history
[[ $(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by version)::text,'[]')) from auth.schema_migrations m") = "$history_before" ]]
auth_history_unchanged=true
v=$(dbread "select (select count(*) from auth.users)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.refresh_tokens)=0")
[[ $v = t ]]
[[ $(role_fingerprint) = "$role_before" ]]
stage=auth_runtime_final_isolation
check_filter; inspect_network runtime_final "$cid" "$mid" "$aid"; verify_three_members
assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip"; verify_runtime_filters; inspect_auth_config
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
[[ $(inspect_peer_sockets "$apid" auth tcp "$authip") = "$runtime_tcp_signature" ]]
[[ $(inspect_peer_sockets "$apid" auth udp "$authip") = "$runtime_udp_signature" ]]
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
stage=rest_holder_create
hname="hypou42a-rest-holder-$suffix"; rname="hypou42a-rest-$suffix"
hid=$(docker create --pull never --platform linux/amd64 --name "$hname" --label "hypou.probe=$mark" \
  --network "$net" --ip "$restip" --dns 127.0.0.1 --cap-drop ALL --security-opt no-new-privileges --read-only \
  --user 1000:1000 --ipc private --cgroupns private --init=false --pids-limit 16 --memory 64m --no-healthcheck --log-driver none \
  --entrypoint /bin/sleep "$authpin" 600)
[[ $hid =~ ^[a-f0-9]{64}$ ]]
holder_env_digest=$(python3 -c 'import json,hashlib,sys; p=[x.split("=",1) for x in json.load(open(sys.argv[1]))[0]["Config"]["Env"]]; e=dict(p); assert len(e)==len(p); print(hashlib.sha256(json.dumps(e,sort_keys=True,separators=(",",":")).encode()).hexdigest())' "$w/auth-image.json")
inspect_rest_holder(){
  docker inspect "$hid" | python3 -c '
import json,sys,hashlib
o=json.load(sys.stdin)[0]; c=o["Config"]; h=o["HostConfig"]; n=sys.argv[2]
assert o["Image"]==sys.argv[1] and o["Id"]==sys.argv[3] and o["Name"]=="/"+sys.argv[4] and c["Labels"]["hypou.probe"]==sys.argv[5]
assert c["User"]=="1000:1000" and c["Entrypoint"]==["/bin/sleep"] and c["Cmd"]==["600"]
assert h["Memory"]==67108864 and h["PidsLimit"]==16
assert h["NetworkMode"]==n and set(o["NetworkSettings"]["Networks"])=={n}
r=o["NetworkSettings"]["Networks"][n]; assert r["IPAMConfig"]["IPv4Address"]==sys.argv[6]
if o["State"]["Running"]: assert r["IPAddress"]==sys.argv[6] and not r["GlobalIPv6Address"]
assert not h["Privileged"] and not h.get("CapAdd") and h["CapDrop"]==["ALL"] and h["ReadonlyRootfs"]
assert h["IpcMode"]=="private" and h["CgroupnsMode"]=="private" and not h["PidMode"] and h.get("Init") is False
assert not h.get("Devices") and not h.get("DeviceRequests") and not h.get("Binds") and not h.get("VolumesFrom")
assert not h.get("PortBindings") and not h.get("PublishAllPorts") and not h.get("ExtraHosts")
assert h["Dns"]==["127.0.0.1"] and h["SecurityOpt"] in (["no-new-privileges"],["no-new-privileges=true"])
assert c["Healthcheck"]["Test"]==["NONE"] and h["LogConfig"]["Type"]=="none"
assert not h.get("Tmpfs") and not o.get("Mounts") and all(not v for v in (o["NetworkSettings"].get("Ports") or {}).values())
pairs=[x.split("=",1) for x in c["Env"]]; e=dict(pairs); assert len(e)==len(pairs)
assert set(e)=={"PATH","GOTRUE_DB_MIGRATIONS_PATH"} and e["GOTRUE_DB_MIGRATIONS_PATH"]=="/usr/local/etc/auth/migrations"
assert hashlib.sha256(json.dumps(e,sort_keys=True,separators=(",",":")).encode()).hexdigest()==sys.argv[7]
' "$authimageid" "$net" "$hid" "$hname" "$mark" "$restip" "$holder_env_digest" 2>/dev/null
}
inspect_rest_holder
[[ $(docker inspect -f '{{.State.Running}}' "$hid") = false ]]
stage=rest_holder_preflight
check_filter; inspect_network rest_holder_pre "$cid" "$mid" "$aid"; verify_three_members
verify_runtime_filters
stage=rest_holder_start
docker start "$hid" >/dev/null 2>&1
inspect_rest_holder; rest_holder_config=true
hpid=$(docker inspect -f '{{.State.Pid}}' "$hid")
[[ $hpid =~ ^[1-9][0-9]*$ && $hpid != "$pid" && $hpid != "$mpid" && $hpid != "$apid" ]]
holder_inode=$(sudo -n stat -Lc %i "/proc/$hpid/ns/net")
holder_pid_inode=$(sudo -n stat -Lc %i "/proc/$hpid/ns/pid")
[[ $holder_inode =~ ^[0-9]+$ && $holder_inode != "$probe_inode" && $holder_inode != "$mail_inode" && $holder_inode != "$auth_inode" && $holder_inode != "$host_inode" ]]
[[ $holder_pid_inode =~ ^[0-9]+$ && $holder_pid_inode != "$db_pid_inode" && $holder_pid_inode != "$mail_pid_inode" && $holder_pid_inode != "$auth_pid_inode" && $holder_pid_inode != "$host_pid_inode" ]]
verify_four_members(){
  docker network inspect "$netid" | python3 -c '
import json,sys
m=json.load(sys.stdin)[0]["Containers"]
assert set(m)==set(sys.argv[1::3])
for i,n,ip in zip(sys.argv[1::3],sys.argv[2::3],sys.argv[3::3]):
 a=m[i]; assert (a["Name"],a["IPv4Address"])==(n,ip+"/29") and not a["IPv6Address"]
' "$cid" "$cname" "$dbip" "$mid" "$mname" "$mailip" "$aid" "$aname" "$authip" "$hid" "$hname" "$restip" 2>/dev/null
}
stage=rest_four_member_network
check_filter; inspect_network rest_four "$cid" "$mid" "$aid" "$hid"; verify_four_members
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip"
assert_private_namespace "$hid" "$hpid" "$holder_inode" "$restip"
rest_four_members=true
verify_holder_identity(){
  local inside host
  inside=$(bounded_exec 5s "$hid" /bin/sh -ec 'a=$(stat -Lc "%d:%i" /proc/1/exe); b=$(stat -Lc "%d:%i" /bin/sleep); test "$a" = "$b"; printf "%s" "$a"; test "$(id -u)" = 1000; awk '"'"'/^Uid:/{if($2==1000&&$3==1000&&$4==1000&&$5==1000)ok++} END{exit !(ok==1)}'"'"' /proc/1/status' 2>/dev/null) || return 1
  host=$(sudo -n stat -Lc '%d:%i' "/proc/$hpid/exe" 2>/dev/null) || return 1
  [[ $inside =~ ^[0-9]+:[1-9][0-9]*$ && $host = "$inside" ]] || return 1
  sudo -n awk '/^Uid:/{if($2==1000&&$3==1000&&$4==1000&&$5==1000)ok++} END{exit !(ok==1)}' "/proc/$hpid/status" >/dev/null 2>&1 || return 1
  assert_private_namespace "$hid" "$hpid" "$holder_inode" "$restip" || return 1
  [[ $(sudo -n stat -Lc %i "/proc/$hpid/ns/pid" 2>/dev/null) = "$holder_pid_inode" ]]
}
stage=rest_holder_inert_identity
verify_holder_identity
holder_tcp=$(inspect_peer_sockets "$hpid" db tcp "$restip")
holder_udp=$(inspect_peer_sockets "$hpid" db udp "$restip")
# All rules live in the holder's verified private network namespace. Install
# before the distroless process joins it; no service may start unfiltered.
rest_rule(){
  local bin=$1 chain=$2; shift 2
  local args=("$@") n=$# target
  (( n>=3 )) || return 1
  [[ ${args[n-2]} = -j ]] || return 1
  target=${args[n-1]}; [[ $target = ACCEPT || $target = DROP ]] || return 1
  sudo -n nsenter -t "$hpid" -n "$bin" -w 4 -I "$chain" "${args[@]:0:n-2}" -m comment --comment "$mark" -j "$target" >/dev/null
}
stage=rest_namespace_filters
for chain in INPUT OUTPUT; do
  rest_rule iptables "$chain" 1 -j DROP
  if [[ $chain = INPUT ]]; then iface=-i; else iface=-o; fi
  rest_rule iptables "$chain" 1 "$iface" lo -p tcp -s 127.0.0.1/32 -d 127.0.0.1/32 --sport 3001 -m conntrack --ctstate ESTABLISHED -j ACCEPT
done
for chain in INPUT OUTPUT; do
  if [[ $chain = INPUT ]]; then iface=-i; else iface=-o; fi
  rest_rule iptables "$chain" 1 "$iface" lo -p tcp -s 127.0.0.1/32 -d 127.0.0.1/32 --dport 3001 -j ACCEPT
  rest_rule ip6tables "$chain" 1 -j DROP
done
rest_rule iptables INPUT 1 -p tcp -s "$dbip/32" --sport 5432 -d "$restip/32" -m conntrack --ctstate ESTABLISHED -j ACCEPT
rest_rule iptables OUTPUT 1 -p tcp -s "$restip/32" -d "$dbip/32" --dport 5432 -j ACCEPT
verify_rest_filters(){
  local bin chain listing
  for bin in iptables ip6tables; do
    for chain in INPUT OUTPUT; do
      listing=$(sudo -n nsenter -t "$hpid" -n "$bin" -w 4 -S "$chain" 2>/dev/null) || return 1
      printf '%s\n' "$listing" | python3 -c '
import sys,shlex
bin,chain,db,rest,mark=sys.argv[1:]
rows=[shlex.split(l) for l in sys.stdin if l.startswith("-A ")]
def row(src=None,dst=None,sport=None,dport=None,ct=False,iface=None,accept=False):
 p=["-A",chain,"-m","comment","--comment",mark,"-j","ACCEPT" if accept else "DROP"]
 if src:p+=["-s",src+"/32"]
 if dst:p+=["-d",dst+"/32"]
 if sport or dport:p+=["-p","tcp","-m","tcp"]
 if sport:p+=["--sport",str(sport)]
 if dport:p+=["--dport",str(dport)]
 if ct:p+=["-m","conntrack","--ctstate","ESTABLISHED"]
 if iface:p+=[iface,"lo"]
 return p
expected=[row()]
if bin=="iptables":
 iface="-i" if chain=="INPUT" else "-o"
 dbrow=row(db,rest,sport=5432,ct=True,accept=True) if chain=="INPUT" else row(rest,db,dport=5432,accept=True)
 expected=[dbrow,row("127.0.0.1","127.0.0.1",dport=3001,iface=iface,accept=True),row("127.0.0.1","127.0.0.1",sport=3001,ct=True,iface=iface,accept=True),row()]
def norm(r):
 assert len(r)%2==0
 return sorted(zip(r[::2],r[1::2]))
assert len(rows)>=len(expected) and all(norm(a)==norm(b) for a,b in zip(rows,expected))
' "$bin" "$chain" "$dbip" "$restip" "$mark" 2>/dev/null || return 1
    done
  done
}
verify_rest_filters; rest_filters=true
stage=rest_process_create
rid=$(docker create --pull never --platform linux/amd64 --name "$rname" --label "hypou.probe=$mark" \
  --network "container:$hid" --cap-drop ALL --security-opt no-new-privileges --read-only \
  --user 1000:1000 --ipc private --cgroupns private --init=false --pids-limit 64 --memory 512m --no-healthcheck --log-driver none \
  --env-file "$w/rest.env" "$restpin")
[[ $rid =~ ^[a-f0-9]{64}$ ]]
rm -- "$w/rest.env"
inspect_rest_config(){
  docker inspect "$rid" | python3 -c '
import hashlib,json,sys
o=json.load(sys.stdin)[0]; c=o["Config"]; h=o["HostConfig"]
assert o["Image"]==sys.argv[1] and o["Id"]==sys.argv[2] and o["Name"]=="/"+sys.argv[3] and c["Labels"]["hypou.probe"]==sys.argv[4]
assert c["User"]=="1000:1000" and not c.get("Entrypoint") and c["Cmd"]==["/bin/postgrest"] and o["Path"]=="/bin/postgrest" and not o.get("Args")
assert h["Memory"]==536870912 and h["PidsLimit"]==64
assert h["NetworkMode"]=="container:"+sys.argv[5] and not o["NetworkSettings"].get("Networks")
assert not h["Privileged"] and not h.get("CapAdd") and h["CapDrop"]==["ALL"] and h["ReadonlyRootfs"]
assert h["IpcMode"]=="private" and h["CgroupnsMode"]=="private" and not h["PidMode"] and h.get("Init") is False
assert not h.get("Devices") and not h.get("DeviceRequests") and not h.get("Binds") and not h.get("VolumesFrom")
assert not h.get("PortBindings") and not h.get("PublishAllPorts") and not h.get("ExtraHosts") and not h.get("Dns")
assert h["SecurityOpt"] in (["no-new-privileges"],["no-new-privileges=true"]) and c["Healthcheck"]["Test"]==["NONE"] and h["LogConfig"]["Type"]=="none"
assert not h.get("Tmpfs") and not o.get("Mounts") and all(not v for v in (o["NetworkSettings"].get("Ports") or {}).values())
pairs=[x.split("=",1) for x in c["Env"]]; assert all(len(x)==2 for x in pairs)
e=dict(pairs); assert len(e)==len(pairs)
assert hashlib.sha256(json.dumps(e,sort_keys=True,separators=(",",":")).encode()).hexdigest()==sys.argv[6]
' "$restimageid" "$rid" "$rname" "$mark" "$hid" "$rest_env_digest" 2>/dev/null
}
inspect_rest_config; rest_config=true
[[ $(docker inspect -f '{{.State.Running}}' "$rid") = false ]]
stage=rest_process_preflight
check_filter; inspect_network rest_start_pre "$cid" "$mid" "$aid" "$hid"; verify_four_members
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip"
verify_runtime_filters; verify_holder_identity; inspect_rest_holder; verify_rest_filters
[[ $(inspect_peer_sockets "$hpid" db tcp "$restip") = "$holder_tcp" ]]
[[ $(inspect_peer_sockets "$hpid" db udp "$restip") = "$holder_udp" ]]
stage=rest_process_start
docker start "$rid" >/dev/null 2>&1
rest_started=true
stage=rest_process_config
inspect_rest_config
rpid=$(docker inspect -f '{{.State.Pid}}' "$rid")
[[ $rpid =~ ^[1-9][0-9]*$ && $rpid != "$hpid" && $rpid != "$pid" && $rpid != "$mpid" && $rpid != "$apid" ]]
rest_pid_inode=$(sudo -n stat -Lc %i "/proc/$rpid/ns/pid")
[[ $rest_pid_inode =~ ^[0-9]+$ && $rest_pid_inode != "$holder_pid_inode" && $rest_pid_inode != "$db_pid_inode" && $rest_pid_inode != "$mail_pid_inode" && $rest_pid_inode != "$auth_pid_inode" && $rest_pid_inode != "$host_pid_inode" ]]
verify_rest_process(){
  [[ $(docker inspect -f '{{.State.Pid}}' "$rid") = "$rpid" ]] || return 1
  [[ $(docker inspect -f '{{.State.Running}}' "$rid") = true ]] || return 1
  [[ $(sudo -n stat -Lc %i "/proc/$rpid/ns/net" 2>/dev/null) = "$holder_inode" ]] || return 1
  [[ $(sudo -n stat -Lc %i "/proc/$rpid/ns/pid" 2>/dev/null) = "$rest_pid_inode" ]] || return 1
  sudo -n awk '/^Uid:/{if($2==1000&&$3==1000&&$4==1000&&$5==1000)ok++} END{exit !(ok==1)}' "/proc/$rpid/status" >/dev/null 2>&1 || return 1
  # Resolve the exact image entry path under the owned running container
  # root, component by component. Never let an absolute symlink select the
  # host root. Read-only image, bounded symlink hops, no traversal above root.
  local a b
  a=$(sudo -n stat -Lc '%d:%i' "/proc/$rpid/exe" 2>/dev/null) || return 1
  b=$(sudo -n python3 -c '
import os,stat,sys
root=sys.argv[1]; pending=["bin","postgrest"]; done=[]; hops=0
while pending:
 part=pending.pop(0)
 if not part or part==".":continue
 if part=="..":
  assert done; done.pop(); continue
 p=os.path.join(root,*done,part); st=os.lstat(p)
 if stat.S_ISLNK(st.st_mode):
  hops+=1; assert hops<=16
  t=os.readlink(p)
  if t.startswith("/"): done=[]
  pending=t.split("/")+pending
 else:
  if pending: assert stat.S_ISDIR(st.st_mode)
  done.append(part)
assert done
st=os.lstat(os.path.join(root,*done))
assert stat.S_ISREG(st.st_mode) and st.st_mode & 0o111
print(str(st.st_dev)+":"+str(st.st_ino))
' "/proc/$rpid/root" 2>/dev/null) || return 1
  [[ $a =~ ^[0-9]+:[1-9][0-9]*$ && $a = "$b" ]]
}
stage=rest_process_identity
verify_rest_process; rest_process=true
stage=rest_process_four_member_post
check_filter; inspect_network rest_four_post "$cid" "$mid" "$aid" "$hid"; verify_four_members
verify_holder_identity; verify_rest_filters
inspect_rest_sockets(){
  local raw parsed kind port owner fd ino field
  raw=$(sudo -n nsenter -t "$hpid" -n ss -H -lntpe 2>/dev/null) || return 1
  parsed=$(printf '%s\n' "$raw" | python3 -c '
import re,sys
ip=sys.argv[1]; seen=set(); result=[]
for row in sys.stdin.read().splitlines():
 m=re.fullmatch(r"LISTEN\s+[0-9]+\s+[0-9]+\s+([0-9.]+):([1-9][0-9]{0,4})\s+0[.]0[.]0[.]0:\*\s+users:\(\(\"(dockerd|postgrest)\",pid=([1-9][0-9]*),fd=([0-9]+)\)\)\s+(.+)",row.strip())
 if not m or not 1<=int(m[2])<=65535: sys.exit(1)
 addr,port,comm,pid,fd,tail=m.groups()
 inos=re.findall(r"(?:^|\s)ino:([1-9][0-9]*)(?=\s|$)",tail)
 if len(inos)!=1 or len(re.findall(r"(?:^|\s)ino:",tail))!=1 or "users:" in tail: sys.exit(1)
 if addr=="127.0.0.11" and comm=="dockerd": kind="dns"
 elif addr==ip and port=="3000" and comm=="postgrest": kind="rest_api"
 elif addr=="127.0.0.1" and port=="3001" and comm=="postgrest": kind="rest_admin"
 else: sys.exit(1)
 if kind in seen: sys.exit(1)
 seen.add(kind); result.append((kind,port,pid,fd,inos[0]))
if not {"rest_api","rest_admin"}<=seen or seen-{"rest_api","rest_admin"} not in (set(),{"dns"}): sys.exit(1)
for r in sorted(result): print(*r)
' "$restip" 2>/dev/null) || return 1
  while read -r kind port owner fd ino field; do
    [[ -z $field && $port =~ ^[1-9][0-9]{0,4}$ && $owner =~ ^[1-9][0-9]*$ && $fd =~ ^[0-9]+$ && $ino =~ ^[1-9][0-9]*$ ]] || return 1
    case "$kind" in
      dns) prove_dns_socket "$hpid" tcp "$port" "$owner" "$fd" "$ino" || return 1;;
      rest_api|rest_admin)
        [[ $owner = "$rpid" && $(sudo -n readlink -- "/proc/$rpid/fd/$fd" 2>/dev/null) = "socket:[$ino]" ]] || return 1
        verify_rest_process || return 1;;
      *) return 1;;
    esac
  done <<< "$parsed"
  printf '%s' "$parsed"
}
stage=rest_process_listener_wait
for _ in {1..20}; do
  if rest_tcp=$(inspect_rest_sockets); then rest_sockets=true; break; fi
  sleep 1
done
[[ $rest_sockets = true ]]
[[ $(inspect_peer_sockets "$hpid" db udp "$restip") = "$holder_udp" ]]
rest_admin_get(){
  local what=$1
  [[ $what = live || $what = ready ]] || return 1
  check_filter || return 1
  inspect_network_meta "$cid" "$mid" "$aid" "$hid" || return 1
  verify_four_members || return 1
  verify_holder_identity || return 1
  verify_rest_filters || return 1
  verify_rest_process || return 1
  [[ $(inspect_rest_sockets) = "$rest_tcp" ]] || return 1
  timeout 6s sudo -n nsenter -t "$hpid" -n env -i PATH=/usr/bin:/bin python3 -c '
import http.client,sys
assert sys.argv[1] in ("live","ready")
c=http.client.HTTPConnection("127.0.0.1",3001,timeout=3)
try:
 c.request("GET","/"+sys.argv[1],headers={"Connection":"close"})
 r=c.getresponse(); assert r.status==200 and r.read(1)==b""
finally: c.close()
' "$what" >/dev/null 2>&1
}
stage=rest_admin_live
rest_admin_get live; rest_live=true
stage=rest_admin_ready
for _ in {1..10}; do
 if rest_admin_get ready; then rest_ready=true; break; fi
 sleep 1
done
[[ $rest_ready = true ]]
stage=rest_actual_db_connections
v=$(dbread "select count(*) filter(where client_addr='$restip'::inet and usename='authenticator' and datname='postgres')>0 and count(*) filter(where client_addr='$authip'::inet and usename='supabase_auth_admin' and datname='postgres')>0 and bool_and((client_addr='$restip'::inet and usename='authenticator' and datname='postgres') or (client_addr='$authip'::inet and usename='supabase_auth_admin' and datname='postgres')) from pg_stat_activity where client_addr is not null")
[[ $v = t ]]; rest_db=true
stage=rest_final_four_member
check_filter; inspect_network rest_four_final "$cid" "$mid" "$aid" "$hid"; verify_four_members
verify_holder_identity; inspect_rest_holder; verify_rest_filters; inspect_rest_config; verify_rest_process
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip"; verify_runtime_filters; inspect_auth_config
[[ $(inspect_rest_sockets) = "$rest_tcp" ]]
[[ $(inspect_peer_sockets "$hpid" db udp "$restip") = "$holder_udp" ]]
[[ $(inspect_peer_sockets "$apid" auth tcp "$authip") = "$runtime_tcp_signature" ]]
[[ $(inspect_peer_sockets "$apid" auth udp "$authip") = "$runtime_udp_signature" ]]
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
stage=rest_remove
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$rid")" = "$mark" ]]
docker rm -fv "$rid" >/dev/null 2>&1
rid=''; rest_removed=true
stage=rest_remove_holder
verify_holder_identity; verify_rest_filters
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$hid")" = "$mark" ]]
docker rm -fv "$hid" >/dev/null 2>&1
hid=''; rest_holder_removed=true
stage=rest_back_three_member
check_filter; inspect_network rest_removed "$cid" "$mid" "$aid"; verify_three_members
verify_runtime_filters; inspect_auth_config
[[ $(inspect_peer_sockets "$apid" auth tcp "$authip") = "$runtime_tcp_signature" ]]

stage=auth_runtime_remove
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$aid")" = "$mark" ]]
docker rm -fv "$aid" >/dev/null 2>&1
aid=''; auth_runtime_removed=true
stage=final_runtime_two_member
check_filter; inspect_network runtime_removed "$cid" "$mid"; verify_members
inspect_config; inspect_mail_config
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$pid" db udp "$dbip") = "$db_udp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail udp "$mailip") = "$mail_udp_signature" ]]
verify_db_auth_config
v=$(dbread "select current_setting('listen_addresses')='$dbip' and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron') and to_regclass('public.items') is null")
[[ $v = t ]]
stage=final_mailpit_empty_after_runtime
mail_count=null; peer_get empty; mail_count=0

# After both runtimes and the REST holder are removed, recheck the blank stack.
stage=rest_role_final_isolation
check_filter; inspect_network rest_role_final "$cid" "$mid"; verify_members
inspect_config; inspect_mail_config
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$pid" db udp "$dbip") = "$db_udp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail udp "$mailip") = "$mail_udp_signature" ]]
verify_db_auth_config
[[ $(role_fingerprint) = "$role_before" ]]
verify_rest_role
[[ $(rest_role_fingerprint) = "$rest_role_before" ]]
[[ $(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by version)::text,'[]')) from auth.schema_migrations m") = "$history_before" ]]
v=$(dbread "select current_setting('listen_addresses')='$dbip' and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron') and to_regclass('public.items') is null and (select count(*) from auth.users)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.refresh_tokens)=0")
[[ $v = t ]]
stage=rest_role_final_mail
mail_count=null; peer_get empty; mail_count=0

# Storage .6 remains absent during the completed prerequisite gates. No Storage container or
# platform migration before these gates are verified.
stage=storage_role_final_isolation
check_filter; inspect_network storage_role_final "$cid" "$mid"; verify_members
inspect_config; inspect_mail_config
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$pid" db udp "$dbip") = "$db_udp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail udp "$mailip") = "$mail_udp_signature" ]]
verify_db_auth_config; verify_storage_role; verify_rest_role
[[ $(role_fingerprint) = "$role_before" ]]
[[ $(rest_role_fingerprint) = "$rest_role_before" ]]
[[ $(storage_role_fingerprint) = "$storage_role_before" ]]
[[ $(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by version)::text,'[]')) from auth.schema_migrations m") = "$history_before" ]]
v=$(dbread "select current_setting('listen_addresses')='$dbip' and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron') and to_regclass('public.items') is null and to_regclass('storage.objects') is null and (select count(*) from auth.users)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.refresh_tokens)=0")
[[ $v = t ]]
stage=storage_role_final_mail
mail_count=null; peer_get empty; mail_count=0

# The proven Auth and REST runtimes have been removed. Reuse the same blank DB
# and empty Mailpit in a separate, exactly three-member Storage migration phase.
# Only the official one-shot migration command is permitted; no Storage API.
stage=storage_migrator_create
sname="hypou42a-storage-$suffix"
[[ -z $(docker ps -aq --filter "name=^/${sname}$") ]]
[[ -f $w/storage.env && ! -L $w/storage.env && $storage_env_digest =~ ^[a-f0-9]{64}$ ]]
sid=$(docker create --pull never --platform linux/amd64 --name "$sname" --label "hypou.probe=$mark" \
  --network "$net" --ip "$storageip" --dns 127.0.0.1 --cap-drop ALL --security-opt no-new-privileges --read-only \
  --user 1000:1000 --workdir /app --ipc private --cgroupns private --init=false --pids-limit 64 --memory 512m \
  --no-healthcheck --log-driver none \
  --tmpfs /tmp:rw,noexec,nosuid,nodev,size=32m,uid=1000,gid=1000,mode=0700 \
  --tmpfs /mnt:rw,noexec,nosuid,nodev,size=32m,uid=1000,gid=1000,mode=0700 \
  --env-file "$w/storage.env" --entrypoint /bin/sleep "$storagepin" 600)
[[ $sid =~ ^[a-f0-9]{64}$ && $sid != "$cid" && $sid != "$mid" ]]
rm -- "$w/storage.env"
inspect_storage_config(){
  docker inspect "$sid" | python3 -c '
import hashlib,json,sys
o=json.load(sys.stdin)[0]; h=o["HostConfig"]; c=o["Config"]; n=sys.argv[2]
assert o["Image"]==sys.argv[1] and c["User"]=="1000:1000" and c["WorkingDir"]=="/app"
assert o["Name"]=="/"+sys.argv[5] and c["Labels"]["hypou.probe"]==sys.argv[6] and o["Id"]==sys.argv[7]
if sys.argv[8]=="migrate": assert c["Entrypoint"]==["/bin/sleep"] and c["Cmd"]==["600"]
else:
 assert sys.argv[8]=="runtime" and c["Entrypoint"]==["/bin/sh"] and c["Cmd"]==["-ec",sys.argv[9]]
assert h["Memory"]==536870912 and h["PidsLimit"]==64
assert h["NetworkMode"]==n and set(o["NetworkSettings"]["Networks"])=={n}
r=o["NetworkSettings"]["Networks"][n]; assert r["IPAMConfig"]["IPv4Address"]==sys.argv[3]
if o["State"]["Running"]: assert r["IPAddress"]==sys.argv[3] and not r["GlobalIPv6Address"]
assert not h["Privileged"] and not h.get("CapAdd") and h["CapDrop"]==["ALL"] and h["ReadonlyRootfs"]
assert h["IpcMode"]=="private" and h["CgroupnsMode"]=="private" and not h["PidMode"] and h.get("Init") is False
assert not h.get("Devices") and not h.get("DeviceRequests") and not h.get("Binds") and not h.get("VolumesFrom")
assert not h.get("PortBindings") and not h.get("PublishAllPorts") and not h.get("ExtraHosts")
assert h["Dns"]==["127.0.0.1"] and h["SecurityOpt"] in (["no-new-privileges"],["no-new-privileges=true"])
assert c["Healthcheck"]["Test"]==["NONE"] and h["LogConfig"]["Type"]=="none"
assert all(not v for v in (o["NetworkSettings"].get("Ports") or {}).values())
assert set(h.get("Tmpfs") or {})=={"/tmp","/mnt"}
assert all(m["Type"]=="tmpfs" and m["Destination"] in {"/tmp","/mnt"} for m in o.get("Mounts",[]))
for path in ("/tmp","/mnt"):
 opts=h["Tmpfs"][path].split(","); assert len(opts)==len(set(opts))
 assert set(opts)=={"rw","nosuid","nodev","noexec","size=32m","uid=1000","gid=1000","mode=0700"}
pairs=[x.split("=",1) for x in c["Env"]]; assert all(len(x)==2 for x in pairs)
e=dict(pairs); assert len(e)==len(pairs)
assert hashlib.sha256(json.dumps(e,sort_keys=True,separators=(",",":")).encode()).hexdigest()==sys.argv[4]
' "$storageimageid" "$net" "$storageip" "$storage_env_digest" "$sname" "$mark" "$sid" "$storage_phase" "$storage_gate" 2>/dev/null
}
stage=storage_migrator_pre_config
inspect_storage_config
[[ $(docker inspect -f '{{.State.Running}}' "$sid") = false ]]
check_filter; inspect_network storage_migrator_pre "$cid" "$mid"; verify_members
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
stage=storage_migrator_start_inert
docker start "$sid" >/dev/null 2>&1
stage=storage_migrator_post_config
inspect_storage_config; storage_config=true
spid=$(docker inspect -f '{{.State.Pid}}' "$sid")
[[ $spid =~ ^[1-9][0-9]*$ && $spid != "$pid" && $spid != "$mpid" ]]
storage_inode=$(sudo -n stat -Lc %i "/proc/$spid/ns/net")
storage_pid_inode=$(sudo -n stat -Lc %i "/proc/$spid/ns/pid")
[[ $storage_inode =~ ^[0-9]+$ && $storage_inode != "$probe_inode" && $storage_inode != "$mail_inode" && $storage_inode != "$host_inode" ]]
[[ $storage_pid_inode =~ ^[0-9]+$ && $storage_pid_inode != "$host_pid_inode" && $storage_pid_inode != "$db_pid_inode" && $storage_pid_inode != "$mail_pid_inode" ]]
verify_storage_members(){
  docker network inspect "$netid" | python3 -c '
import json,sys
m=json.load(sys.stdin)[0]["Containers"]
assert set(m)==set(sys.argv[1::3]) and len(m)==3
for i,n,ip in zip(sys.argv[1::3],sys.argv[2::3],sys.argv[3::3]):
 a=m[i]; assert (a["Name"],a["IPv4Address"])==(n,ip+"/29") and not a["IPv6Address"]
' "$cid" "$cname" "$dbip" "$mid" "$mname" "$mailip" "$sid" "$sname" "$storageip" 2>/dev/null
}
stage=storage_three_member_network
check_filter; inspect_network storage_post "$cid" "$mid" "$sid"; verify_storage_members
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
assert_private_namespace "$sid" "$spid" "$storage_inode" "$storageip"
storage_three_members=true
verify_storage_inert_identity(){
  local inside host proc_exe sleep_exe expected=${1:-/bin/sleep}
  [[ $expected = /bin/sleep || $expected = /bin/sh || $expected = /usr/local/bin/node ]] || return 1
  stage=storage_inert_container_exe_read
  inside=$(bounded_exec 5s "$sid" /bin/sh -ec '
    a=$(stat -Lc "%d:%i" /proc/1/exe) || exit 1
    b=$(stat -Lc "%d:%i" "$1") || exit 1
    printf "%s %s" "$a" "$b"
  ' -- "$expected" 2>/dev/null) || return 1
  stage=storage_inert_container_exe_match
  [[ $inside =~ ^([0-9]+:[1-9][0-9]*)[[:space:]]([0-9]+:[1-9][0-9]*)$ ]] || return 1
  proc_exe=${BASH_REMATCH[1]}; sleep_exe=${BASH_REMATCH[2]}
  [[ $proc_exe = "$sleep_exe" ]] || return 1
  stage=storage_inert_host_exe_match
  host=$(sudo -n stat -Lc '%d:%i' "/proc/$spid/exe" 2>/dev/null) || return 1
  [[ $host =~ ^[0-9]+:[1-9][0-9]*$ && $host = "$proc_exe" ]] || return 1
  stage=storage_inert_container_uid
  bounded_exec 5s "$sid" /bin/sh -ec '
    test "$(id -u)" = 1000
    test "$(id -g)" = 1000
    awk '"'"'/^Uid:/{if($2==1000 && $3==1000 && $4==1000 && $5==1000)ok++} END{exit !(ok==1)}'"'"' /proc/1/status
  ' >/dev/null 2>&1 || return 1
  stage=storage_inert_host_uid
  sudo -n awk '/^Uid:/{if($2==1000 && $3==1000 && $4==1000 && $5==1000)ok++} END{exit !(ok==1)}' "/proc/$spid/status" >/dev/null 2>&1 || return 1
  stage=storage_inert_namespace_recheck
  assert_private_namespace "$sid" "$spid" "$storage_inode" "$storageip" || return 1
  [[ $(sudo -n stat -Lc %i "/proc/$spid/ns/pid" 2>/dev/null) = "$storage_pid_inode" ]] || return 1
}
verify_storage_inert_identity; storage_process=true
stage=storage_migrator_input_files
# Inspect only fixed paths inside the immutable owned image. No Node code runs
# here; .env and unexpected migration count fail closed before the one-shot.
bounded_exec 8s "$sid" /bin/sh -ec '
  test "$(pwd)" = /app
  test -f /usr/local/bin/node && test -x /usr/local/bin/node
  test -f /app/dist/scripts/migrate-call.js && test -r /app/dist/scripts/migrate-call.js
  test ! -e /app/.env && test ! -L /app/.env
  test -d /app/migrations/tenant
  set -- /app/migrations/tenant/*.sql
  test "$#" = 83
  for f do test -f "$f" && test -r "$f" || exit 1; done
  test -f /app/migrations/tenant/0082-inline-path-helper-functions.sql
  test -f /app/migrations/tenant/0083-restore-storage-rls.sql
' >/dev/null 2>&1
stage=j59_83_stock_file_digests
bounded_exec 25s "$sid" /bin/sh -ec 'set -eu
test ! -L /app && test ! -L /app/migrations && test ! -L /app/migrations/tenant || exit 1
cd /app/migrations/tenant
n=0
for f in ./* ./.[!.]* ./..?*; do
  if test -e "$f" || test -L "$f"; then
    test -f "$f" && test ! -L "$f" && test -r "$f" || exit 1
    n=$((n+1))
  fi
done
test "$n" = 83
while IFS='"'"' '"'"' read -r h size f; do
  test "$(wc -c < "$f" | tr -d '"'"'[:space:]'"'"')" = "$size" || exit 1
  v=$(sha256sum "$f") || exit 1
  test "$v" = "$h  $f" || exit 1
done <<'"'"'J59_TENANT_MANIFEST'"'"'
822ae07d4783158bc1912bb623e5107cc9002d519e1143a9c200ed6ee18b6d0f 8 0001-initialmigration.sql
41d2b264437766b360ad421c4b1b80e5bb34c1503779408eefe5827238b2a098 2099 00010-search-files-search-function.sql
c638dbaccf8829122fc2e05148bcb82596baf288cd497bed7a2cdaa5a4d99e09 7916 0002-storage-schema.sql
db57ad79bd7ecf1ea6a8099b38bf376886d6b2181ba65b9e9c0556ed245dea8b 1019 0003-pathtoken-column.sql
05b32aad858e4644202e6ac43413cfee30e61d7e9ad51c42b082cfb21235c7bd 57 0004-add-migrations-rls.sql
ce7f8b2e360f49df2a0f7d8ed0fd4bc63c6907f2890e84cfc377d9050118fb06 367 0005-add-size-functions.sql
d4acac148b3a952336a9f739cdbdee22a573bca5cda247a8272beacd0b6a1aa0 376 0006-change-column-name-in-get-size.sql
c87aa8ea3c6509171728880538cc26e7233896a8f927af3bc5b351a1706610e3 54 0007-add-rls-to-buckets.sql
1d881092aea62e83493f1a9c4cb4f101f3035a08d62be84a7e7970ee0c6f0f48 84 0008-add-public-to-buckets.sql
841c3ee6ed4885bc59f55db8d6eec293c6188a670d049737552c03a0ba714dc9 855 0009-fix-search-function.sql
922302d623209192a5a85c6bdd0bf21b64cc3bded6e1d048c66d98c7dfdd83eb 355 0011-add-trigger-to-auto-update-updated_at-column.sql
55ba2318864bfc0cc1f4db871d0874c70d445fa8f2b12e4543960403bd88ee9a 92 0012-add-automatic-avif-detection-flag.sql
07d0b1e8299b70eeeda0841969772aecdbd0788eda9dbada7806afdc8ed9d06e 180 0013-add-bucket-custom-limits.sql
9e34ab4fc380e1cdd4748bcac368cd628c247962bdd58f8311a44f1b29e918ec 567 0014-use-bytes-for-max-size.sql
572c4c802fce193ed5d63eba166922b5469d863d1eae460dd06cdcb1594bab9a 415 0015-add-can-insert-object-function.sql
a4c7a068bb3212a015879859f3c7b8e1ed92998a671fbf3a9bdfd827cf5e0e67 80 0016-add-version.sql
00edfd4aefba445959c977fd1a510bd7900dcf9679bbc24615d43ad9768dd0da 77 0017-drop-owner-foreign-key.sql
c895bce18e7900b793a61a8bac57e02d18a51ac3683ddcf6e169919164025c8f 418 0018-add_owner_id_column_deprecate_owner.sql
97345b8589da8fc5af940ffc6675b8616d21431f7e8bc5a9287d861e8b51e526 74 0019-alter-default-value-objects-id.sql
aaab6b1331cd5a0a9172982dfc7c4951a4e7a2b5b063417c4ab8d67d0ff1d0fe 1859 0020-list-objects-with-delimiter.sql
d8f5094ea9696065da7764479ff5cee29a8575404a05f31342495f98d1685319 3921 0021-s3-multipart-uploads.sql
700352759f3d889c23046b7bba351138d6e10bd8791768c504f68c7ffd98d8f4 161 0022-s3-multipart-uploads-big-ints.sql
d7ac7494c872ebecb7fa23f28519e4d39f12a078589bea279baec3c1b5b2625e 2051 0023-optimize-search-function.sql
698fe461ed74e3aad76cbde00cfaad164d8e42ee3a09b3ae78206383131e4be7 163 0024-operation-function.sql
76fd2bf4d248c2fb0de10d37e0053416cb0ff4527eceed7e517768895a8eb78e 170 0025-custom-metadata.sql
7bc1859424c6a3365652c0a515029a74611db34e9c4c15815dc9184e630ce3c0 5364 0026-objects-prefixes.sql
94f974e15beb7cd31a488b5ba7b93e77cba814a886906d3ac31a288b4274e95a 1642 0027-search-v2.sql
489fb03c0f0ab5a840159862293be426509551d01e3116d4d8d344ac346a8cde 206 0028-object-bucket-name-sorting.sql
f4322a848c2594de79f5d23138c4f4535fe6c42c470d1f36c1ddf7d1908e0472 3621 0029-create-prefixes.sql
9db4e414c38eeafb74f064e01041b830ac65381335b6a924c6bbadb0c2d6ce68 3448 0030-update-object-levels.sql
1774c6f25b4f901dc9658a4ada698e5044baef436d65bbeccba39f3ec39f371a 219 0031-objects-level-index.sql
4dce2ff86cf07dcb246ab26d2126d46b91a209aa6a9a8bdb8c7d94e3b6836a70 227 0032-backward-compatible-index-on-objects.sql
911a2e28d8a6b4556b19067902f0d98db40e9609f052484de614a81c824637be 246 0033-backward-compatible-index-on-prefixes.sql
c96dac7648248e7be31ad6e62a84810564f8e22d331013e541e111e62adeab44 5388 0034-optimize-search-function-v1.sql
ae70ba3d823686797d98577d47a6439fbbc68ed7d3faf2b6877805b1ad9b0079 339 0035-add-insert-trigger-prefixes.sql
07cdc57294abdec92dc795963f819ee821a81b966be86d87033a7d425f5cfeb8 4165 0036-optimise-existing-functions.sql
87302c6579e5d6fca31e665ba1496471e2b9b61bc76dd95979ec57d1fa1bf58f 541 0037-add-bucket-name-length-trigger.sql
1990ef579540844e013580a03bf87ea5d37c37686dcad11e81503d8e443805b9 3712 0038-iceberg-catalog-flag-on-buckets.sql
2291cbc6a9b993f13b199bea3466c2ba7d9355ff71c20ecb8d705b063a899cfd 3241 0039-add-search-v2-sort-support.sql
41f89116ea7e5613ebf7d8dde5901615c61b51193651b6c74638136eb7efc18e 9039 0040-fix-prefix-race-conditions-optimized.sql
38660947af9046b085c4f118ef618bb89ebc4b60ab1fec2095326bc023f09c6f 2549 0041-add-object-level-update-trigger.sql
24679c76007dc978f323e197f71f83e2b6733814c348c4b6d60e4db06163f89f 1329 0042-rollback-prefix-triggers.sql
e5544d66aa7142d51dfe9cfc9eaf5008bc91eb8e59ea603e8f2d6e99a82ce800 444 0043-fix-object-level.sql
a6d094603db7e2c7403b7af40356cbf8559842566d9fbdd78befa7c152633d3f 354 0044-vector-bucket-type.sql
e0c697bd27b5362d0cca5140b195253f1e683aa1975f67261d43988fc2b89b44 1896 0045-vector-buckets.sql
17cb1614d8028d3a17b234ca50e0677f2c0d094706f9e16e9a3d25ba74b4ac2c 659 0046-buckets-objects-grants.sql
0d13ec23e5e11b9a5d916129e6d40cf1b043a742f49147fd507f5b7b8e2945cf 559 0047-iceberg-table-metadata.sql
e4f553f2a6751fe16956d18ec1b0e3aeac6b0d320c8aa00778c19dca7920bb8a 4873 0048-iceberg-catalog-ids.sql
6491c61da34e9d37b06b9a48849cec131720b363ba10aed47d4c6e7caa25a136 178 0049-buckets-objects-grants-postgres.sql
669dc711aad19b0208449279725868dcf0a2ebb9fd784e21709fe04346f254ee 31917 0050-search-v2-optimised.sql
986b49c9afd56b26cc988340ea8232cd97010db8633187a80420297985abf91b 325 0051-index-backward-compatible-search.sql
430124dff4889f43c2104dcad14d2516ac0ddb5fc6280d81536b5e8f6954960a 2682 0052-drop-not-used-indexes-and-functions.sql
05c90c28b853c0d4eab3ace7a71f001a50acb40b21643ecb759e593bf5b79aa7 100 0053-drop-index-lower-name.sql
6fe0a0cf45cc1b55a8eec3224dc78c38c0ba68436a6760ea6230771668e3e14d 106 0054-drop-index-object-level.sql
ec334dd0d3533b6ea53de3ed5fef2160fedb786a4555881d8f7bf6b84ee4d30d 1033 0055-prevent-direct-deletes.sql
ea67346e94fbd5098568aa20c95425da27d3ab60c7a02d1f036e3df47cd887c3 12080 0056-fix-optimized-search-function.sql
46005bc435e5ec8fc5a55a73cfae7ead29d63a7cfd3e0a2fce922fe6939f8482 86 0057-s3-multipart-uploads-metadata.sql
ccf8810a70bf78f3fff0f8601596dba221197fb81d572cd8119bea164771382a 1691 0058-operation-ergonomics.sql
499f0d892dcfd4b791a7e84300fd14132424a84047df1eb7848896bace224816 405 0059-drop-unused-functions.sql
afa17616e4b842690f51227d5890f1ef7d00f8f8e7035eb6173ec7793e53a3a6 1349 0060-optimize-existing-functions-again.sql
7e1f854f81d3775e338ecfed200c30711d2c38e304ac372ca580864f940f2f5a 597 0061-mark-filename-immutable.sql
65525a911066368e0375190045de813964b4c8052985a877a5521ccdb9944e07 1496 0062-object-versioning-core.sql
4656900fd7953a821f45802baa85b83456a7334a0923fd53dee6c886cccf69b3 12779 0063-fix-search-name-relative-to-prefix.sql
4351d651632bb62841d75f0a85ea8b23b62e141a53fd08d0426ce60f44672d20 4410 0064-fix-search-by-timestamp-sqli.sql
426ed592dbded48288f4c619a6d01ea7f76ea5031b4378ff5a9c8fcd2b9667f1 843 0065-objects-key-version-index.sql
2b0a54803b59d6888ee7f39112fd9308b804795deae5232db59664a2ff030913 199 0066-objects-current-version-index.sql
40b424187dae61ce84463c2fc65fd6f86552c3aa8af50436fc18ffbf89e19636 193 0067-objects-null-version-index.sql
03a3832e3b2cbda93f36ce0de5b962d881fefe5d497321a09e9833e118c04139 5592 0068-bucket-lifecycle-configuration.sql
393f7b36e34a577167a77b226aabf478b529cedf0b2a66b1ac2ea9bdeaf82a7e 288 0069-validate-bucket-lifecycle-constraints.sql
91ea7e1303a5e2443323bdb652a189084287599a68d0abc1e44ff4d7a617f164 80302 0070-list-objects-with-versions.sql
d5d0a454b5d6a7c4d9d800721e053f33f1615d89ed7e5cbc440667a88c2a0d82 188 0071-objects-delete-marker-index.sql
5b98355d75c7e3c0c87c2cc746ff17006a5f081c8641b457beec74fc0691da04 104 0072-drop-bucketid-objname-index.sql
d652d1f599fb879baebbdd20d2d43ff96cc6e5d1aa086a0e87feff2ad76bd750 1153 0073-revoke-grants-to-unused-operations.sql
60fb345d3c03dd8a629a73aa6b296743a9c9f81887c9cc81af8fcf71d9994ec0 885 0074-unlock-object-versioning.sql
f710375fbd569d8af66c71c9582a5abeeef4dd481744110e0171d0965630db65 870 0075-enforce-bucket-lifecycle-update-role.sql
6ed59af15ccf744b9a9ff8a1cc34b58a45ab2f7cafee50d3e305229d95a5dde6 2888 0076-noncurrent-lifecycle.sql
cdd2f92d11e519bd566e4bc8d42df0cca4458293b9c411e71594c2c06722e733 210 0077-noncurrent-lifecycle-archived-order-index.sql
ba09c1d78afda8a80d4f5af676880c65f3246088c33d0c21f135e302c38be03f 256 0078-noncurrent-lifecycle-archived-due-index.sql
45cab4f5bb2f5b264ba517562d3f1d42d4715359a73d885e9a70a5ddb5967e82 14384 0079-lifecycle-writer-coordination.sql
177f1bb4b9150c0bc5e2b4c6bc0aa409ebe8a9588115feb077bd1ec95dfcdbb3 1660 0080-revoke-extra-lifecycle-postgres-grants.sql
23109e0d202bfbe2231633b2b5da41d8275352be77fd311e92df9846236cb5a7 188 0081-s3-multipart-uploads-parts-index.sql
62ef3bee6a04869c3dfe47832f29f62e0333fa9e7e902cf2d69afde29e368f8b 1195 0082-inline-path-helper-functions.sql
cbaa1fc345562bf767d5cf955dd316ae6e4ab8b0e376957f2a21d392af2e4e75 1218 0083-restore-storage-rls.sql
J59_TENANT_MANIFEST
' >/dev/null 2>&1
j59_stock_exact=true
verify_storage_empty_mnt(){
  bounded_exec 5s "$sid" /bin/sh -ec '
    test -d /mnt && test ! -L /mnt
    test "$(stat -c "%a:%u:%g" /mnt)" = 700:1000:1000
    test -r /mnt && test -x /mnt
    # Shell glob enumeration preserves newline names and includes hidden entries
    # and dangling symlinks; do not infer emptiness from captured ls output.
    for entry in /mnt/* /mnt/.[!.]* /mnt/..?*; do
      if test -e "$entry" || test -L "$entry"; then exit 1; fi
    done
  ' >/dev/null 2>&1
}
verify_storage_empty_mnt
stage=storage_inert_listener_check
storage_tcp_signature=$(inspect_peer_sockets "$spid" db tcp "$storageip")
storage_udp_signature=$(inspect_peer_sockets "$spid" db udp "$storageip")
# Namespace-only DB egress, no provider/SMTP/DNS. Install before any official
# migration code executes; the holder remains inert, and no service listens.
stage=storage_egress_restrict
sudo -n nsenter -t "$spid" -n iptables -w 4 -I OUTPUT 1 -m comment --comment "$mark" -j DROP >/dev/null
sudo -n nsenter -t "$spid" -n iptables -w 4 -I OUTPUT 1 -p tcp -d "$dbip/32" --dport 5432 -m comment --comment "$mark" -j ACCEPT >/dev/null
sudo -n nsenter -t "$spid" -n ip6tables -w 4 -I OUTPUT 1 -m comment --comment "$mark" -j DROP >/dev/null
verify_storage_egress(){
  local a b
  a=$(sudo -n nsenter -t "$spid" -n iptables -w 4 -S OUTPUT | grep '^-A ' | head -2) || return 1
  b=$(sudo -n nsenter -t "$spid" -n ip6tables -w 4 -S OUTPUT | grep '^-A ' | head -1) || return 1
  [[ "$a" = "-A OUTPUT -d $dbip/32 -p tcp -m tcp --dport 5432 -m comment --comment $mark -j ACCEPT"$'\n'"-A OUTPUT -m comment --comment $mark -j DROP" ]] || return 1
  [[ "$b" = "-A OUTPUT -m comment --comment $mark -j DROP" ]]
}
verify_storage_egress; storage_egress=true
stage=storage_migrate_preflight
check_filter; inspect_network storage_migrate_pre "$cid" "$mid" "$sid"; verify_storage_members
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
assert_private_namespace "$sid" "$spid" "$storage_inode" "$storageip"
verify_storage_egress; inspect_storage_config; verify_storage_inert_identity
verify_storage_empty_mnt
[[ $(inspect_peer_sockets "$spid" db tcp "$storageip") = "$storage_tcp_signature" ]]
[[ $(inspect_peer_sockets "$spid" db udp "$storageip") = "$storage_udp_signature" ]]
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
verify_db_auth_config; verify_storage_role; verify_rest_role
[[ $(storage_role_fingerprint) = "$storage_role_before" ]]
# Only the pinned, official migration entry point. No runtime process, API,
# outbound host or provider calls, or application SQL.
stage=storage_platform_migrate
bounded_exec 120s --workdir /app "$sid" /usr/local/bin/node /app/dist/scripts/migrate-call.js >/dev/null 2>&1
storage_migrated=true
verify_storage_history(){
  local value
  value=$(dbread "select count(*)=84 and count(distinct id)=84 and min(id)=0 and max(id)=83 and count(*) filter(where id=0 and name='create-migrations-table')=1 and count(*) filter(where id=82 and name='inline-path-helper-functions')=1 and count(*) filter(where id=83 and name='restore-storage-rls')=1 and count(distinct name)=84 and coalesce(bool_and(hash ~ '^[0-9a-f]{40}$'),false) from storage.migrations") || return 1
  [[ $value = t ]]
}
verify_storage_empty_tables(){
  local value
  value=$(dbread "select (select count(*) from storage.buckets)=0 and (select count(*) from storage.objects)=0 and (select count(*) from auth.users)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.refresh_tokens)=0 and to_regclass('public.items') is null") || return 1
  [[ $value = t ]]
}
stage=storage_migration_history
verify_storage_history; storage_history=true
stage=storage_migration_tables_empty
verify_storage_empty_tables; storage_table=true
verify_storage_empty_mnt; storage_empty=true
stage=storage_post_migrate_isolation
check_filter; inspect_network storage_post_migrate "$cid" "$mid" "$sid"; verify_storage_members
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
assert_private_namespace "$sid" "$spid" "$storage_inode" "$storageip"
verify_storage_egress; inspect_storage_config; verify_storage_inert_identity
[[ $(inspect_peer_sockets "$spid" db tcp "$storageip") = "$storage_tcp_signature" ]]
[[ $(inspect_peer_sockets "$spid" db udp "$storageip") = "$storage_udp_signature" ]]
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail udp "$mailip") = "$mail_udp_signature" ]]
verify_db_auth_config; verify_storage_role; verify_rest_role
[[ $(role_fingerprint) = "$role_before" ]]
[[ $(rest_role_fingerprint) = "$rest_role_before" ]]
[[ $(storage_role_fingerprint) = "$storage_role_before" ]]
[[ $(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by version)::text,'[]')) from auth.schema_migrations m") = "$history_before" ]]
verify_storage_history; verify_storage_empty_tables; verify_storage_empty_mnt
stage=storage_runtime_env_recover
# Recover only the owned, exact migrator env; image defaults are removed after
# digest verification. The service fixture token is passed privately on stdin.
docker inspect "$sid" | python3 -c '
import hashlib,json,sys
o=json.load(sys.stdin)[0]; assert o["Id"]==sys.argv[1] and o["Config"]["Labels"]["hypou.probe"]==sys.argv[2]
pairs=[v.split("=",1) for v in o["Config"]["Env"]]; assert all(len(x)==2 for x in pairs)
e=dict(pairs); assert len(e)==len(pairs)
assert hashlib.sha256(json.dumps(e,sort_keys=True,separators=(",",":")).encode()).hexdigest()==sys.argv[3]
for k in ("PATH","NODE_VERSION","VERSION"): del e[k]
assert all(chr(10) not in v and chr(13) not in v for v in e.values())
for k,v in sorted(e.items()): print(k+"="+v)
' "$sid" "$mark" "$storage_env_digest" >"$w/storage-runtime.env" 2>/dev/null
stage=storage_history_fingerprint
storage_history_before=$(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by id)::text,'[]')) from storage.migrations m")
[[ $storage_history_before =~ ^[a-f0-9]{32}$ ]]
stage=storage_migrator_remove
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$sid")" = "$mark" ]]
docker rm -fv "$sid" >/dev/null 2>&1
sid=''; storage_removed=true
stage=storage_migration_final_isolation
check_filter; inspect_network storage_migration_final "$cid" "$mid"; verify_members
inspect_config; inspect_mail_config
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$pid" db udp "$dbip") = "$db_udp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail udp "$mailip") = "$mail_udp_signature" ]]
verify_db_auth_config; verify_storage_role; verify_rest_role
[[ $(role_fingerprint) = "$role_before" ]]
[[ $(rest_role_fingerprint) = "$rest_role_before" ]]
[[ $(storage_role_fingerprint) = "$storage_role_before" ]]
[[ $(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by version)::text,'[]')) from auth.schema_migrations m") = "$history_before" ]]
verify_storage_history; verify_storage_empty_tables
v=$(dbread "select current_setting('listen_addresses')='$dbip' and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron') and to_regclass('public.items') is null")
[[ $v = t ]]
stage=storage_migration_final_mail
mail_count=null; peer_get empty; mail_count=0

# Runtime is separate from the one-shot and only starts after a new, exactly
# verified private namespace at the same reserved address. The exact ephemeral
# environment is reused; the service fixture JWT is never an argument or log.
stage=storage_health_token_prepare
python3 -c '
import base64,hashlib,hmac,json,re,sys,time
pairs=[v.rstrip(chr(10)).split("=",1) for v in open(sys.argv[1])]; e=dict(pairs)
assert len(e)==len(pairs)
s=e["AUTH_JWT_SECRET"]; assert re.fullmatch("[a-f0-9]{64}",s)
t=e["SERVICE_KEY"]; assert re.fullmatch(r"[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+",t)
h,p,signature=t.split(".")
def dec(x):return base64.urlsafe_b64decode(x+"="*((4-len(x)%4)%4))
assert json.loads(dec(h))=={"alg":"HS256","typ":"JWT"}
v=json.loads(dec(p)); assert v["role"]=="service_role" and v["aud"]=="authenticated" and v["exp"]>int(time.time())
assert hmac.compare_digest(dec(signature),hmac.new(s.encode(),(h+"."+p).encode(),hashlib.sha256).digest())
print(t)
' "$w/storage-runtime.env" >"$w/storage-health.jwt" 2>/dev/null
stage=storage_runtime_create
storage_phase=runtime
storage_gate='
umask 077
for _ in $(seq 1 120); do
  if [ -f /tmp/hypou-storage-release ]; then
    [ "$(cat /tmp/hypou-storage-release)" = ready ] || exit 1
    rm /tmp/hypou-storage-release
    exec /usr/local/bin/node /app/dist/start/server.js
  fi
  sleep 1
done
exit 1'
[[ -z $(docker ps -aq --filter "name=^/${sname}$") ]]
sid=$(docker create --pull never --platform linux/amd64 --name "$sname" --label "hypou.probe=$mark" \
  --network "$net" --ip "$storageip" --dns 127.0.0.1 --cap-drop ALL --security-opt no-new-privileges --read-only \
  --user 1000:1000 --workdir /app --ipc private --cgroupns private --init=false --pids-limit 64 --memory 512m \
  --no-healthcheck --log-driver none \
  --tmpfs /tmp:rw,noexec,nosuid,nodev,size=32m,uid=1000,gid=1000,mode=0700 \
  --tmpfs /mnt:rw,noexec,nosuid,nodev,size=32m,uid=1000,gid=1000,mode=0700 \
  --env-file "$w/storage-runtime.env" --entrypoint /bin/sh "$storagepin" -ec "$storage_gate")
[[ $sid =~ ^[a-f0-9]{64}$ && $sid != "$cid" && $sid != "$mid" ]]
rm -- "$w/storage-runtime.env"
inspect_storage_config
[[ $(docker inspect -f '{{.State.Running}}' "$sid") = false ]]
stage=storage_runtime_pre_filter
check_filter; inspect_network storage_runtime_pre "$cid" "$mid"; verify_members
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
stage=storage_runtime_inert_start
docker start "$sid" >/dev/null 2>&1
inspect_storage_config; storage_runtime_config=true
spid=$(docker inspect -f '{{.State.Pid}}' "$sid")
[[ $spid =~ ^[1-9][0-9]*$ && $spid != "$pid" && $spid != "$mpid" ]]
storage_inode=$(sudo -n stat -Lc %i "/proc/$spid/ns/net")
storage_pid_inode=$(sudo -n stat -Lc %i "/proc/$spid/ns/pid")
[[ $storage_inode =~ ^[0-9]+$ && $storage_inode != "$probe_inode" && $storage_inode != "$mail_inode" && $storage_inode != "$host_inode" ]]
[[ $storage_pid_inode =~ ^[0-9]+$ && $storage_pid_inode != "$host_pid_inode" && $storage_pid_inode != "$db_pid_inode" && $storage_pid_inode != "$mail_pid_inode" ]]
stage=storage_runtime_gate_identity
check_filter; inspect_network storage_runtime_post "$cid" "$mid" "$sid"; verify_storage_members
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
assert_private_namespace "$sid" "$spid" "$storage_inode" "$storageip"
verify_storage_inert_identity /bin/sh
bounded_exec 5s "$sid" /bin/sh -ec '
 test ! -e /tmp/hypou-storage-release && test ! -L /tmp/hypou-storage-release
 test ! -e /tmp/hypou-storage-release.tmp && test ! -L /tmp/hypou-storage-release.tmp
 test "$(pwd)" = /app
 test -f /usr/local/bin/node && test -x /usr/local/bin/node
 test -f /app/dist/start/server.js && test -r /app/dist/start/server.js
 test ! -e /app/.env && test ! -L /app/.env
' >/dev/null 2>&1
verify_storage_empty_mnt
storage_runtime_inert_tcp=$(inspect_peer_sockets "$spid" db tcp "$storageip")
storage_runtime_inert_udp=$(inspect_peer_sockets "$spid" db udp "$storageip")
# Strict namespace-local rules before any server execution: outbound to DB
# only, replies to the verified DB peer health connection, no Mailpit, S3 or
# provider routes, and IPv6 deny. The shared bridge filters stay in place.
stage=storage_runtime_filters
storage_rt_rule(){
  local bin=$1 op=$2 chain=$3; shift 3
  local args=("$@") n=$# target
  (( n>=3 )) || return 1
  [[ ${args[n-2]} = -j ]] || return 1
  target=${args[n-1]}; [[ $target = ACCEPT || $target = DROP ]] || return 1
  sudo -n nsenter -t "$spid" -n "$bin" -w 4 "$op" "$chain" "${args[@]:0:n-2}" -m comment --comment "$mark" -j "$target" >/dev/null
}
storage_rt_rule iptables -I OUTPUT 1 -j DROP
storage_rt_rule iptables -I OUTPUT 1 -p tcp -s "$storageip/32" --sport 5000 -d "$dbip/32" -m conntrack --ctstate ESTABLISHED -j ACCEPT
storage_rt_rule iptables -I OUTPUT 1 -p tcp -s "$storageip/32" -d "$dbip/32" --dport 5432 -j ACCEPT
storage_rt_rule iptables -I INPUT 1 -j DROP
storage_rt_rule iptables -I INPUT 1 -p tcp -s "$dbip/32" --sport 5432 -d "$storageip/32" -m conntrack --ctstate ESTABLISHED -j ACCEPT
storage_rt_rule iptables -I INPUT 1 -p tcp -s "$dbip/32" -d "$storageip/32" --dport 5000 -j ACCEPT
storage_rt_rule ip6tables -I OUTPUT 1 -j DROP
storage_rt_rule ip6tables -I INPUT 1 -j DROP
verify_storage_runtime_filters(){
  local chain bin listing
  for bin in iptables ip6tables; do
    for chain in INPUT OUTPUT; do
      listing=$(sudo -n nsenter -t "$spid" -n "$bin" -w 4 -S "$chain" 2>/dev/null) || return 1
      printf '%s\n' "$listing" | python3 -c '
import sys,shlex
bin,chain,db,storage,mark=sys.argv[1:]
rows=[shlex.split(l) for l in sys.stdin if l.startswith("-A ")]
def row(src=None,dst=None,sport=None,dport=None,ct=False,accept=False):
 p=["-A",chain,"-m","comment","--comment",mark,"-j","ACCEPT" if accept else "DROP"]
 if src: p+=["-s",src+"/32"]
 if dst: p+=["-d",dst+"/32"]
 if sport or dport: p+=["-p","tcp","-m","tcp"]
 if sport: p+=["--sport",str(sport)]
 if dport: p+=["--dport",str(dport)]
 if ct:p+=["-m","conntrack","--ctstate","ESTABLISHED"]
 return p
expected=[row()]
if bin=="iptables":
 if chain=="INPUT": expected=[row(db,storage,dport=5000,accept=True),row(db,storage,sport=5432,ct=True,accept=True),row()]
 else: expected=[row(storage,db,dport=5432,accept=True),row(storage,db,sport=5000,ct=True,accept=True),row()]
def norm(r):
 assert len(r)%2==0
 return sorted(zip(r[::2],r[1::2]))
assert len(rows)>=len(expected) and all(norm(a)==norm(b) for a,b in zip(rows,expected))
' "$bin" "$chain" "$dbip" "$storageip" "$mark" 2>/dev/null || return 1
    done
  done
}
verify_storage_runtime_filters
stage=storage_runtime_release_preflight
check_filter; inspect_network storage_runtime_release "$cid" "$mid" "$sid"; verify_storage_members
assert_private_namespace "$sid" "$spid" "$storage_inode" "$storageip"
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
inspect_storage_config; verify_storage_runtime_filters; verify_storage_inert_identity /bin/sh
[[ $(inspect_peer_sockets "$spid" db tcp "$storageip") = "$storage_runtime_inert_tcp" ]]
[[ $(inspect_peer_sockets "$spid" db udp "$storageip") = "$storage_runtime_inert_udp" ]]
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
verify_db_auth_config; verify_storage_role; verify_rest_role
verify_storage_history; verify_storage_empty_tables; verify_storage_empty_mnt
[[ $(storage_role_fingerprint) = "$storage_role_before" ]]
storage_runtime_isolation=true
stage=storage_runtime_release
bounded_exec 5s "$sid" /bin/sh -ec 'umask 077; set -C; printf ready >/tmp/hypou-storage-release.tmp; ln /tmp/hypou-storage-release.tmp /tmp/hypou-storage-release; rm /tmp/hypou-storage-release.tmp' >/dev/null 2>&1
inspect_storage_runtime_sockets(){
  local raw parsed kind port owner fd ino field
  raw=$(sudo -n nsenter -t "$spid" -n ss -H -lntpe 2>/dev/null) || return 1
  parsed=$(printf '%s\n' "$raw" | python3 -c '
import re,sys
ip=sys.argv[1]; hp=sys.argv[2]; seen=set(); result=[]
for row in sys.stdin.read().splitlines():
 m=re.fullmatch(r"LISTEN\s+[0-9]+\s+[0-9]+\s+([0-9.]+):([1-9][0-9]{0,4})\s+0[.]0[.]0[.]0:\*\s+users:\(\(\"([^\"\r\n]+)\",pid=([1-9][0-9]*),fd=([0-9]+)\)\)\s+(.+)",row.strip())
 if not m or not 1<=int(m[2])<=65535: sys.exit(1)
 addr,port,comm,pid,fd,tail=m.groups()
 inos=re.findall(r"(?:^|\s)ino:([1-9][0-9]*)(?=\s|$)",tail)
 if len(inos)!=1 or len(re.findall(r"(?:^|\s)ino:",tail))!=1 or "users:" in tail: sys.exit(1)
 if addr=="127.0.0.11" and comm=="dockerd": kind="dns"
 elif addr==ip and port=="5000" and pid==hp: kind="storage"
 else: sys.exit(1)
 if kind in seen: sys.exit(1)
 seen.add(kind); result.append((kind,port,pid,fd,inos[0]))
if seen not in ({"storage"},{"storage","dns"}): sys.exit(1)
for r in sorted(result): print(*r)
' "$storageip" "$spid" 2>/dev/null) || return 1
  while read -r kind port owner fd ino field; do
    [[ -z $field && $port =~ ^[1-9][0-9]{0,4}$ && $owner =~ ^[1-9][0-9]*$ && $fd =~ ^[0-9]+$ && $ino =~ ^[1-9][0-9]*$ ]] || return 1
    case "$kind" in
      dns) prove_dns_socket "$spid" tcp "$port" "$owner" "$fd" "$ino" || return 1;;
      storage)
        [[ $owner = "$spid" && $(sudo -n readlink -- "/proc/$spid/fd/$fd" 2>/dev/null) = "socket:[$ino]" ]] || return 1
        verify_storage_inert_identity /usr/local/bin/node || return 1;;
      *) return 1;;
    esac
  done <<< "$parsed"
  printf '%s' "$parsed"
}
stage=storage_runtime_wait
for _ in {1..45}; do
  if verify_storage_inert_identity /usr/local/bin/node; then
    storage_runtime_started=true
    if storage_runtime_tcp=$(inspect_storage_runtime_sockets); then storage_runtime_listener=true; break; fi
  fi
  sleep 1
done
[[ $storage_runtime_started = true && $storage_runtime_listener = true ]]
[[ $(inspect_peer_sockets "$spid" db udp "$storageip") = "$storage_runtime_inert_udp" ]]
storage_health_preflight(){
  check_filter || return 1
  inspect_network_meta "$cid" "$mid" "$sid" || return 1
  verify_storage_members || return 1
  assert_private_namespace "$sid" "$spid" "$storage_inode" "$storageip" || return 1
  assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip" || return 1
  assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip" || return 1
  inspect_storage_config || return 1
  verify_storage_runtime_filters || return 1
  verify_storage_inert_identity /usr/local/bin/node || return 1
  [[ $(inspect_storage_runtime_sockets) = "$storage_runtime_tcp" ]] || return 1
  [[ $(inspect_peer_sockets "$spid" db udp "$storageip") = "$storage_runtime_inert_udp" ]] || return 1
}
stage=storage_runtime_status_preflight
storage_health_preflight
stage=storage_runtime_status_get
timeout 6s sudo -n nsenter -t "$pid" -n env -i PATH=/usr/bin:/bin python3 -c '
import http.client,ipaddress,sys
host=sys.argv[1]; assert ipaddress.ip_address(host).version==4
c=http.client.HTTPConnection(host,5000,timeout=3)
try:
 c.request("GET","/status",headers={"Connection":"close"})
 r=c.getresponse(); assert r.status==200 and r.read(1)==b""
finally: c.close()
' "$storageip" >/dev/null 2>&1
storage_runtime_status=true
stage=storage_runtime_health_preflight
storage_health_preflight
stage=storage_runtime_authenticated_health_get
# The fixture service key is confined to the verified DB namespace health
# request, on stdin; never placed in argv, logs, or the receipt.
timeout 6s sudo -n nsenter -t "$pid" -n env -i PATH=/usr/bin:/bin python3 -c '
import http.client,ipaddress,json,re,sys
host=sys.argv[1]; assert ipaddress.ip_address(host).version==4
t=sys.stdin.read(4097).strip(); assert len(t)<=4096 and re.fullmatch(r"[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+",t)
c=http.client.HTTPConnection(host,5000,timeout=3)
try:
 c.request("GET","/health",headers={"Authorization":"Bearer "+t,"Accept":"application/json","Connection":"close"})
 r=c.getresponse(); assert r.status==200
 data=r.read(4097); assert len(data)<=4096
 j=json.loads(data); assert isinstance(j,dict) and j=={"healthy":True} and j["healthy"] is True
finally: c.close()
' "$storageip" <"$w/storage-health.jwt" >/dev/null 2>&1
rm -- "$w/storage-health.jwt"
storage_runtime_health=true
stage=storage_runtime_db_connection
# The runtime must prove a real private DB session, not merely a health-shaped
# HTTP response. No other service is active on a TCP DB connection in this phase.
v=$(dbread "select count(*)>0 and bool_and(client_addr='$storageip'::inet and usename='supabase_storage_admin' and datname='postgres') from pg_stat_activity where client_addr is not null")
[[ $v = t ]]; storage_runtime_db=true
stage=storage_runtime_history
verify_storage_history
[[ $(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by id)::text,'[]')) from storage.migrations m") = "$storage_history_before" ]]
storage_history_same=true
verify_storage_empty_tables
[[ $(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by version)::text,'[]')) from auth.schema_migrations m") = "$history_before" ]]
verify_storage_role; verify_rest_role
[[ $(role_fingerprint) = "$role_before" ]]
[[ $(rest_role_fingerprint) = "$rest_role_before" ]]
[[ $(storage_role_fingerprint) = "$storage_role_before" ]]
stage=storage_runtime_final_isolation
storage_health_preflight
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$pid" db udp "$dbip") = "$db_udp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail udp "$mailip") = "$mail_udp_signature" ]]
# TUS FileStore 2.1.2 creates /mnt/stub during route registration; constructor
# does not write object files. Allow only that exact real empty private directory
# (or complete absence if its asynchronous mkdir has not run), no other entry.
verify_storage_runtime_file_store(){
  local observed
  observed=$(bounded_exec 5s "$sid" /bin/sh -ec '
    test -d /mnt && test ! -L /mnt
    test "$(stat -c "%a:%u:%g" /mnt)" = 700:1000:1000
    test -r /mnt && test -x /mnt
    count=0
    for entry in /mnt/* /mnt/.[!.]* /mnt/..?*; do
      if test -e "$entry" || test -L "$entry"; then
        test "$entry" = /mnt/stub || exit 1
        count=$((count+1))
        test "$count" = 1 || exit 1
      fi
    done
    if test "$count" = 0; then printf empty; exit 0; fi
    test -d /mnt/stub && test ! -L /mnt/stub
    test "$(stat -c "%a:%u:%g" /mnt/stub)" = 700:1000:1000
    test -r /mnt/stub && test -x /mnt/stub
    for entry in /mnt/stub/* /mnt/stub/.[!.]* /mnt/stub/..?*; do
      if test -e "$entry" || test -L "$entry"; then exit 1; fi
    done
    printf empty_stub_directory
  ' 2>/dev/null) || return 1
  [[ $observed = empty || $observed = empty_stub_directory ]] || return 1
  storage_runtime_file_state=$observed
}
verify_storage_runtime_file_store
stage=storage_runtime_remove
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$sid")" = "$mark" ]]
docker rm -fv "$sid" >/dev/null 2>&1
sid=''; storage_runtime_removed=true
stage=storage_runtime_final_two_members
check_filter; inspect_network storage_runtime_removed "$cid" "$mid"; verify_members
inspect_config; inspect_mail_config
assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip"
assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip"
inspect_tcp_listeners; [[ $listener_signature = "$initial_listener_signature" ]]
[[ $(inspect_peer_sockets "$pid" db udp "$dbip") = "$db_udp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]]
[[ $(inspect_peer_sockets "$mpid" mail udp "$mailip") = "$mail_udp_signature" ]]
verify_db_auth_config; verify_storage_role; verify_rest_role
[[ $(role_fingerprint) = "$role_before" ]]
[[ $(rest_role_fingerprint) = "$rest_role_before" ]]
[[ $(storage_role_fingerprint) = "$storage_role_before" ]]
[[ $(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by version)::text,'[]')) from auth.schema_migrations m") = "$history_before" ]]
[[ $(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by id)::text,'[]')) from storage.migrations m") = "$storage_history_before" ]]
verify_storage_history; verify_storage_empty_tables
v=$(dbread "select current_setting('listen_addresses')='$dbip' and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron') and to_regclass('public.items') is null")
[[ $v = t ]]
stage=storage_runtime_final_mail
mail_count=null; peer_get empty; mail_count=0

# J44 exact reviewed first sterile tranche. The prior platform gates ran and
# all Auth/REST/Storage service runtimes and holders have been removed. Only
# the owned PostgreSQL/Mailpit pair remains, and no application client exists.
verify_app_sterile_pair(){
  local scope="${1:-app_pair}" v
  case "$scope" in app_pair|app_post1|app_post3) ;; *) return 1;; esac
  stage="${scope}_filter"
  check_filter || return 1
  stage="${scope}_network_meta"
  inspect_network_meta "$cid" "$mid" || return 1
  stage="${scope}_members"
  verify_members || return 1
  stage="${scope}_db_config"
  inspect_config || return 1
  stage="${scope}_mail_config"
  inspect_mail_config || return 1
  stage="${scope}_db_namespace"
  assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip" || return 1
  stage="${scope}_mail_namespace"
  assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip" || return 1
  stage="${scope}_db_tcp_inspect"
  inspect_tcp_listeners || return 1
  stage="${scope}_db_tcp_signature"
  [[ $listener_signature = "$initial_listener_signature" ]] || return 1
  stage="${scope}_db_udp_signature"
  [[ $(inspect_peer_sockets "$pid" db udp "$dbip") = "$db_udp_signature" ]] || return 1
  stage="${scope}_mail_tcp_signature"
  [[ $(inspect_peer_sockets "$mpid" mail tcp "$mailip") = "$mail_tcp_signature" ]] || return 1
  stage="${scope}_mail_udp_signature"
  [[ $(inspect_peer_sockets "$mpid" mail udp "$mailip") = "$mail_udp_signature" ]] || return 1
  stage="${scope}_removed_services"
  [[ -z $aid && -z $hid && -z $rid && -z $sid ]] || return 1
  stage="${scope}_db_auth_config"
  if ! verify_db_auth_config; then
    case "$stage" in
      db_hba_file_bytes|db_hba_bind_settings|db_hba_parsed_rules|db_bootstrap_scram|db_auth_role_identity|db_no_tcp_query_failed|db_tcp_connections_present|db_no_tcp_query_unexpected) stage="${scope}_$stage";;
      *) stage="${scope}_db_auth_config_failed";;
    esac
    return 1
  fi
  stage="${scope}_storage_role"
  verify_storage_role || return 1
  stage="${scope}_rest_role"
  verify_rest_role || return 1
  stage="${scope}_role_fingerprints"
  stage="${scope}_auth_role_fingerprint"
  [[ $(role_fingerprint) = "$role_before" ]] || return 1
  stage="${scope}_rest_role_fingerprint"
  [[ $(rest_role_fingerprint) = "$rest_role_before" ]] || return 1
  stage="${scope}_storage_role_fingerprint"
  [[ $(storage_role_fingerprint) = "$storage_role_before" ]] || return 1
}
# This query checks actual worker state rather than package availability. If
# either queue catalog already exists, require it empty; never install one here.
verify_app_workers_off(){
  local v name present scope="${1:-app_pair}"
  stage="${scope}_workers_off"
  v=$(dbread "select current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron|logical replication worker' or client_addr is not null) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null)") || return 1
  [[ $v = t ]] || return 1
  for name in cron.job net.http_request_queue; do
  stage="${scope}_worker_catalog_presence"
    present=$(dbread "select to_regclass('$name') is not null") || return 1
    [[ $present = t || $present = f ]] || return 1
    if [[ $present = t ]]; then
  stage="${scope}_worker_catalog_empty"
      v=$(dbread "select count(*)=0 from $name") || return 1
      [[ $v = t ]] || return 1
    fi
  done
}
verify_app_base_unchanged(){
  local v scope="${1:-app_pair}"
  stage="${scope}_auth_history"
  [[ $(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by version)::text,'[]')) from auth.schema_migrations m") = "$history_before" ]] || return 1
  stage="${scope}_storage_history"
  [[ $(dbread "select md5(coalesce(jsonb_agg(to_jsonb(m) order by id)::text,'[]')) from storage.migrations m") = "$storage_history_before" ]] || return 1
  stage="${scope}_storage_history_shape"
  verify_storage_history || return 1
  stage="${scope}_base_rows_empty"
  v=$(dbread "select (select count(*) from storage.objects)=0 and (select count(*) from auth.users)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.refresh_tokens)=0") || return 1
  [[ $v = t ]]
}
# One read-only migration session probe, then exact source bytes via stdin in a
# distinct psql process. Fixed search_path only on the session (no role change).
app_psql(){
  bounded_exec 40s -i --env 'PGOPTIONS=-c search_path=public,extensions' "$cid" psql -X -w -h /var/run/postgresql -U postgres -d postgres -v ON_ERROR_STOP=1 "$@"
}
stage=app_tranche_platform_pre
verify_app_sterile_pair; verify_app_workers_off; verify_app_base_unchanged
v=$(app_psql -At -c "select current_user='postgres' and session_user='postgres' and current_database()='postgres' and current_schemas(false)=array['public','extensions']::name[] and inet_client_addr() is null and (select not rolsuper and rolcreatedb and rolcreaterole and rolcanlogin and rolreplication and rolbypassrls and rolinherit and rolconnlimit=-1 and rolvaliduntil is null from pg_roles where rolname=current_user) and has_schema_privilege(current_user,'public','USAGE') and has_schema_privilege(current_user,'public','CREATE') and has_schema_privilege(current_user,'extensions','USAGE') and to_regprocedure('gen_random_uuid()') is not null" 2>/dev/null)
[[ $v = t ]]
# The pinned official supautils v4.0.1 hook delegates narrowly scoped CREATE/
# ALTER POLICY for the exact effective role and allowlisted table OID. Stock
# postgres has no storage_admin membership, so do not grant or switch roles.
# Source: pinned PG29a3c686, config blob8226d7 and v4.0.1 policy_grants.c.
# Prove actual stock hook settings in the direct postgres session.
app_diag_postgres_bool(){
  local val
  if val=$(app_psql -At -c "$1" 2>/dev/null); then
    case "$val" in t) printf true;; f) printf false;; *) printf null;; esac
  else
    printf null
  fi
}
stage=app_tranche_stock_policy_hook
diag_supautils_preload=$(app_diag_postgres_bool "select 'supautils'=any(regexp_split_to_array(replace(current_setting('session_preload_libraries'),'\"',''),'[[:space:]]*,[[:space:]]*'))")
diag_supautils_policy_guc=$(app_diag_postgres_bool "select current_setting('supautils.policy_grants',true) is not null and exists(select 1 from pg_settings where name='supautils.policy_grants')")
diag_supautils_policy_stock=$(app_diag_postgres_bool "select coalesce(current_setting('supautils.policy_grants',true)::jsonb='{\"postgres\":[\"auth.audit_log_entries\",\"auth.flow_state\",\"auth.identities\",\"auth.instances\",\"auth.mfa_amr_claims\",\"auth.mfa_challenges\",\"auth.mfa_factors\",\"auth.oauth_clients\",\"auth.one_time_tokens\",\"auth.refresh_tokens\",\"auth.saml_providers\",\"auth.saml_relay_states\",\"auth.sessions\",\"auth.sso_domains\",\"auth.sso_providers\",\"auth.users\",\"realtime.messages\",\"realtime.subscription\",\"storage.buckets\",\"storage.buckets_analytics\",\"storage.objects\",\"storage.prefixes\",\"storage.s3_multipart_uploads\",\"storage.s3_multipart_uploads_parts\"]}'::jsonb,false)")
diag_supautils_storage_objects=$(app_diag_postgres_bool "select coalesce((current_setting('supautils.policy_grants',true)::jsonb->'postgres') ? 'storage.objects',false)")
diag_supautils_storage_buckets=$(app_diag_postgres_bool "select coalesce((current_setting('supautils.policy_grants',true)::jsonb->'postgres') ? 'storage.buckets',false)")
diag_supautils_version=$(app_diag_postgres_bool "select exists(select 1 from pg_settings where name='supautils.version' and setting='4.0.1' and context='internal')")
diag_supautils_sighup=$(app_diag_postgres_bool "select exists(select 1 from pg_settings where name='supautils.policy_grants' and context='sighup')")
diag_supautils_superuser=$(app_diag_postgres_bool "select coalesce(current_setting('supautils.privileged_extensions_superuser',true)='supabase_admin',false)")
diag_storage_member=$(app_diag_postgres_bool "select pg_has_role('postgres','supabase_storage_admin','MEMBER')")
diag_storage_set=$(app_diag_postgres_bool "select pg_has_role('postgres','supabase_storage_admin','SET')")
diag_auth_users_owner=$(app_diag_postgres_bool "select exists(select 1 from pg_class where oid=to_regclass('auth.users') and pg_get_userbyid(relowner)='supabase_auth_admin')")
diag_auth_helpers_owner=$(app_diag_postgres_bool "select count(*)=3 and bool_and(pg_get_userbyid(proowner)='supabase_auth_admin') from pg_proc where oid in (to_regprocedure('auth.uid()'),to_regprocedure('auth.role()'),to_regprocedure('auth.email()'))")
diag_storage_tables_owner=$(app_diag_postgres_bool "select count(*)=2 and bool_and(pg_get_userbyid(relowner)='supabase_storage_admin') from pg_class where oid in (to_regclass('storage.buckets'),to_regclass('storage.objects'))")
diag_storage_folder_owner=$(app_diag_postgres_bool "select exists(select 1 from pg_proc where oid=to_regprocedure('storage.foldername(text)') and pg_get_userbyid(proowner)='supabase_storage_admin')")
diag_storage_usage=$(app_diag_postgres_bool "select pg_has_role('postgres','supabase_storage_admin','USAGE')")
[[ $diag_supautils_preload = true && $diag_supautils_policy_guc = true && $diag_supautils_policy_stock = true && $diag_supautils_storage_objects = true && $diag_supautils_storage_buckets = true && $diag_supautils_version = true && $diag_supautils_sighup = true && $diag_supautils_superuser = true && $diag_storage_member = false && $diag_storage_set = false && $diag_auth_users_owner = true && $diag_auth_helpers_owner = true && $diag_storage_tables_owner = true && $diag_storage_folder_owner = true && $diag_storage_usage = false ]]
app_stock_policy_hook=true
stage=app_tranche_real_helpers
v=$(dbread "select (select count(*)=2 from pg_attribute where attrelid='auth.users'::regclass and not attisdropped and ((attname='id' and atttypid='uuid'::regtype and attnotnull) or (attname='raw_user_meta_data' and atttypid='jsonb'::regtype))) and exists(select 1 from pg_constraint c join pg_attribute a on a.attrelid=c.conrelid and a.attname='id' where c.conrelid='auth.users'::regclass and c.contype='p' and c.conkey=array[a.attnum]::smallint[]) and (select count(*)=3 from pg_proc p where (p.oid=to_regprocedure('auth.uid()') and p.prorettype='uuid'::regtype) or (p.oid=to_regprocedure('auth.role()') and p.prorettype='text'::regtype) or (p.oid=to_regprocedure('storage.foldername(text)') and p.prorettype='text[]'::regtype)) and to_regclass('storage.buckets') is not null and to_regclass('storage.objects') is not null and (select count(*)=3 from pg_roles where rolname in ('anon','authenticated','service_role')) and exists(select 1 from pg_roles where rolname='authenticator') and (select count(*) from storage.buckets)=0 and not pg_has_role('postgres','supabase_storage_admin','USAGE') and not pg_has_role('postgres','supabase_storage_admin','MEMBER') and not pg_has_role('postgres','supabase_storage_admin','SET') and has_table_privilege('postgres','storage.buckets','INSERT') and has_table_privilege('postgres','auth.users','TRIGGER')")
[[ $v = t ]]
stage=app_tranche_blank_public
v=$(dbread "select not exists(select 1 from pg_class c join pg_namespace n on n.oid=c.relnamespace where n.nspname='public' and c.relname in ('acquisition_attribution', 'acquisition_attribution_pkey', 'admin_audit_logs', 'admin_audit_logs_created_at_idx', 'admin_audit_logs_pkey', 'ai_validation_throttle', 'ai_validation_throttle_pkey', 'beta_testers', 'beta_testers_email_unique', 'beta_testers_pkey', 'blocked_users', 'blocked_users_blocker_id_blocked_id_key', 'blocked_users_pkey', 'call_sessions', 'call_sessions_pkey', 'call_sessions_room_name_key', 'conversation_archives', 'conversation_archives_conversation_id_idx', 'conversation_archives_pkey', 'conversation_hype_states', 'conversation_hype_states_pkey', 'conversation_hype_states_user_id_idx', 'conversations', 'conversations_match_id_key', 'conversations_match_id_unique', 'conversations_pkey', 'device_tokens', 'device_tokens_pkey', 'device_tokens_token_key', 'favorites', 'favorites_pkey', 'favorites_user_id_item_id_key', 'idx_ai_throttle_user_ts', 'idx_call_sessions_callee_status', 'idx_call_sessions_conversation', 'idx_device_tokens_user', 'idx_item_images_item', 'idx_items_status', 'idx_items_user_id', 'idx_match_items_item', 'idx_match_items_match', 'idx_matches_user_a', 'idx_matches_user_b', 'idx_messages_conversation', 'idx_swipes_item_id', 'idx_swipes_swiper_id', 'incident_updates', 'incident_updates_pkey', 'item_images', 'item_images_pkey', 'item_videos', 'item_videos_item_id_unique', 'item_videos_pkey', 'items', 'items_pkey', 'marketing_spend', 'marketing_spend_period_idx', 'marketing_spend_pkey', 'match_items', 'match_items_match_id_item_id_key', 'match_items_pkey', 'matches', 'matches_items_unique', 'matches_pkey', 'messages', 'messages_pkey', 'notifications', 'notifications_pkey', 'nps_responses', 'nps_responses_created_at_idx', 'nps_responses_pkey', 'observability_events', 'observability_events_created_at_idx', 'observability_events_error_idx', 'observability_events_id_seq', 'observability_events_pkey', 'observability_events_trace_id_idx', 'product_events', 'product_events_event_user_occurred_at_idx', 'product_events_name_occurred_at_idx', 'product_events_pkey', 'product_events_user_occurred_at_idx', 'profiles', 'profiles_pkey', 'profiles_user_id_key', 'public_profiles', 'ratings', 'ratings_match_id_rater_id_key', 'ratings_pkey', 'ratings_unique_per_rater_match', 'reports', 'reports_pkey', 'reports_unique_pending', 'site_settings', 'site_settings_pkey', 'swipes', 'swipes_pkey', 'swipes_swiper_id_item_id_key', 'system_incidents', 'system_incidents_pkey', 'uniq_active_call_per_conversation', 'uptime_checks', 'uptime_checks_pkey', 'user_app_presence', 'user_app_presence_pkey', 'user_categories', 'user_categories_pkey', 'user_categories_user_id_category_key', 'user_roles', 'user_roles_pkey', 'user_roles_user_id_role_key', 'user_suspensions', 'user_suspensions_active_idx', 'user_suspensions_pkey', 'video_likes', 'video_likes_pkey', 'video_likes_video_id_user_id_key', 'waitlist', 'waitlist_converted_at_idx', 'waitlist_email_key', 'waitlist_pkey', 'waitlist_referral_code_key')) and not exists(select 1 from pg_proc p join pg_namespace n on n.oid=p.pronamespace where n.nspname='public' and p.proname in ('accept_match', 'admin_set_user_suspension', 'audit_staff_mutation', 'cancel_match', 'check_for_match', 'check_trade_completion', 'confirm_trade_delivery', 'create_conversation_on_accept', 'create_proposal', 'deactivate_items_on_trade_completion', 'enforce_call_sessions_update_guard', 'enforce_item_value_lock', 'enforce_match_items_limit', 'enforce_matches_update_guard', 'enforce_messages_update_guard', 'enforce_profiles_update_guard', 'enforce_rating_integrity', 'expire_ringing_calls', 'get_my_matches', 'get_user_ratings_with_items', 'get_waitlist_position', 'handle_new_user', 'handle_trade_completion', 'has_role', 'increment_video_view', 'is_conversation_blocked', 'is_conversation_participant', 'is_item_owner', 'is_match_participant', 'is_staff', 'is_user_suspended', 'mark_waitlist_conversion', 'nearby_items', 'notify_call_ended', 'notify_on_match', 'notify_on_trade_confirmed', 'notify_push', 'recommended_items', 'record_database_uptime_check', 'record_profile_signup_event', 'register_beta_tester', 'reject_match', 'reject_suspended_user_action', 'set_app_presence', 'soft_delete_item', 'soft_delete_message', 'toggle_video_like', 'tr_push_call_ringing', 'tr_push_match_accepted', 'tr_push_missed_call', 'tr_push_new_message', 'tr_push_new_proposal', 'update_updated_at_column')) and not exists(select 1 from pg_trigger where tgrelid='auth.users'::regclass and tgname='on_auth_user_created') and not exists(select 1 from pg_policy where polrelid='storage.objects'::regclass and polname in ('Anyone can view item videos storage', 'Authenticated users can upload chat media', 'Authenticated users can upload item videos', 'Avatar images are publicly accessible', 'Item images are publicly accessible', 'Public can view chat media', 'Users can delete item images', 'Users can delete own avatar', 'Users can delete own chat media', 'Users can delete own item videos', 'Users can update item images', 'Users can update own avatar', 'Users can update own chat media', 'Users can update own item videos', 'Users can upload item images', 'Users can upload own avatar', 'Users can upload own chat media', 'Users can upload own item videos')) and not exists(select 1 from pg_type t join pg_namespace n on n.oid=t.typnamespace where n.nspname='public' and t.typname='app_role')")
[[ $v = t ]]
stage=app_tranche_publication_pre
# No bootstrap is made here. Only the actual original empty explicit
# publication is admitted. Ownership and memberships are preserved by DDL.
v=$(dbread "select count(*)=1 and bool_and(not puballtables and pg_get_userbyid(pubowner)='postgres' and pubinsert and pubupdate and pubdelete and pubtruncate) from pg_publication where pubname='supabase_realtime'")
[[ $v = t ]]
v=$(dbread "select not exists(select 1 from pg_publication_rel r join pg_publication p on p.oid=r.prpubid where p.pubname='supabase_realtime') and not exists(select 1 from pg_publication_namespace r join pg_publication p on p.oid=r.pnpubid where p.pubname='supabase_realtime')")
[[ $v = t ]]
# Hash only catalog snapshots, never credentials or object data. Base table
# owners/ACL/RLS, base policies/triggers, publication and default privileges
# must remain unchanged apart from the explicitly reviewed new policies/triggers.
app_base_owner_acl_fingerprint(){
  dbread "select md5(coalesce(jsonb_agg(jsonb_build_object('shape',to_jsonb(c)-'relpages'-'reltuples'-'relallvisible'-'relallfrozen'-'relhastriggers'-'relfrozenxid'-'relminmxid') order by c.oid)::text,'[]')) from pg_class c where c.oid in ('auth.users'::regclass,'storage.buckets'::regclass,'storage.objects'::regclass)"
}
app_default_acl_fingerprint(){
  dbread "select md5(coalesce(jsonb_agg(to_jsonb(a) order by a.oid)::text,'[]')) from pg_default_acl a"
}
app_storage_base_policy_fingerprint(){
  dbread "select md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname not in ('Anyone can view item videos storage', 'Authenticated users can upload chat media', 'Authenticated users can upload item videos', 'Avatar images are publicly accessible', 'Item images are publicly accessible', 'Public can view chat media', 'Users can delete item images', 'Users can delete own avatar', 'Users can delete own chat media', 'Users can delete own item videos', 'Users can update item images', 'Users can update own avatar', 'Users can update own chat media', 'Users can update own item videos', 'Users can upload item images', 'Users can upload own avatar', 'Users can upload own chat media', 'Users can upload own item videos')"
}
app_auth_base_trigger_fingerprint(){
  dbread "select md5(coalesce(jsonb_agg(to_jsonb(t) order by t.oid)::text,'[]')) from pg_trigger t where t.tgrelid='auth.users'::regclass and not t.tgisinternal and t.tgname<>'on_auth_user_created'"
}
app_publication_fingerprint(){
  dbread "select md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_publication p where p.pubname='supabase_realtime'"
}
app_base_owner_before=$(app_base_owner_acl_fingerprint); [[ $app_base_owner_before =~ ^[0-9a-f]{32}$ ]]
app_default_acl_before=$(app_default_acl_fingerprint); [[ $app_default_acl_before =~ ^[0-9a-f]{32}$ ]]
app_storage_base_policy_before=$(app_storage_base_policy_fingerprint); [[ $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
app_auth_base_trigger_before=$(app_auth_base_trigger_fingerprint); [[ $app_auth_base_trigger_before =~ ^[0-9a-f]{32}$ ]]
app_publication_before=$(app_publication_fingerprint); [[ $app_publication_before =~ ^[0-9a-f]{32}$ ]]
app_net_namespace_fingerprint(){
  dbread "select md5(coalesce(jsonb_agg(to_jsonb(n) order by n.oid)::text,'[]')) from pg_namespace n where n.nspname='net'"
}
verify_app_no_pgnet(){
  local v present
  app_no_pgnet_verified=false
  stage=app_prefix_no_pgnet_absence
  v=$(dbread "select exists(select 1 from pg_namespace where nspname='extensions') and not exists(select 1 from pg_extension where extname='pg_net') and to_regclass('net.http_request_queue') is null and to_regclass('net._http_response') is null and not exists(select 1 from pg_namespace n where n.nspname='net' and (exists(select 1 from pg_depend d where d.refclassid='pg_namespace'::regclass and d.refobjid=n.oid) or exists(select 1 from pg_class c where c.relnamespace=n.oid) or exists(select 1 from pg_proc p where p.pronamespace=n.oid) or exists(select 1 from pg_type t where t.typnamespace=n.oid)))") || return 1
  [[ $v = t ]] || return 1
  stage=app_prefix_net_namespace_unchanged
  v=$(app_net_namespace_fingerprint) || return 1
  [[ $v =~ ^[0-9a-f]{32}$ && $v = "$app_net_namespace_before" ]] || return 1
  stage=app_prefix_vault_empty
  present=$(dbread "select to_regclass('vault.secrets') is not null") || return 1
  [[ $present = t || $present = f ]] || return 1
  if [[ $present = t ]]; then
    v=$(dbread "select count(*)=0 from vault.secrets") || return 1
    [[ $v = t ]] || return 1
  fi
  app_no_pgnet_verified=true
}
stage=app_prefix_net_namespace_baseline
app_net_namespace_before=$(app_net_namespace_fingerprint)
[[ $app_net_namespace_before =~ ^[0-9a-f]{32}$ ]]
verify_app_no_pgnet
app_cron_namespace_fingerprint(){
  dbread "select md5(coalesce(jsonb_agg(to_jsonb(n) order by n.oid)::text,'[]')) from pg_namespace n where n.nspname='cron'"
}
verify_app_no_pgcron(){
  local v
  app_no_pgcron_verified=false
  stage=app_prefix_no_pgcron_absence
  v=$(dbread "select not exists(select 1 from pg_extension where extname='pg_cron') and to_regclass('cron.job') is null and to_regclass('cron.job_run_details') is null and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_cron') and not exists(select 1 from pg_namespace n where n.nspname='cron' and (exists(select 1 from pg_depend d where d.refclassid='pg_namespace'::regclass and d.refobjid=n.oid) or exists(select 1 from pg_class c where c.relnamespace=n.oid) or exists(select 1 from pg_proc p where p.pronamespace=n.oid) or exists(select 1 from pg_type t where t.typnamespace=n.oid)))") || return 1
  [[ $v = t ]] || return 1
  stage=app_prefix_cron_namespace_unchanged
  v=$(app_cron_namespace_fingerprint) || return 1
  [[ $v =~ ^[0-9a-f]{32}$ && $v = "$app_cron_namespace_before" ]] || return 1
  app_no_pgcron_verified=true
}
stage=app_prefix_cron_namespace_baseline
app_cron_namespace_before=$(app_cron_namespace_fingerprint)
[[ $app_cron_namespace_before =~ ^[0-9a-f]{32}$ ]]
verify_app_no_pgcron
verify_app_preserved_catalogs(){
  local scope="${1:-app_pair}"
  stage="${scope}_base_owner_acl"
  [[ $(app_base_owner_acl_fingerprint) = "$app_base_owner_before" ]] || return 1
  stage="${scope}_default_acl"
  [[ $(app_default_acl_fingerprint) = "$app_default_acl_before" ]] || return 1
  stage="${scope}_storage_policy_fingerprint"
  [[ $(app_storage_base_policy_fingerprint) = "$app_storage_base_policy_before" ]] || return 1
  stage="${scope}_auth_trigger_fingerprint"
  [[ $(app_auth_base_trigger_fingerprint) = "$app_auth_base_trigger_before" ]] || return 1
  stage="${scope}_publication_fingerprint"
  [[ $(app_publication_fingerprint) = "$app_publication_before" ]]
}
stage=app_tranche_exact_base_owners
v=$(dbread "select (select count(*)=2 and bool_and(pg_get_userbyid(relowner)='supabase_storage_admin') from pg_class where oid in ('storage.buckets'::regclass,'storage.objects'::regclass)) and (select count(*)=1 and bool_and(pg_get_userbyid(relowner)='supabase_auth_admin') from pg_class where oid='auth.users'::regclass) and (select count(*)=3 and bool_and(pg_get_userbyid(proowner)='supabase_auth_admin') from pg_proc where oid in (to_regprocedure('auth.uid()'),to_regprocedure('auth.role()'),to_regprocedure('auth.email()'))) and (select count(*)=1 and bool_and(pg_get_userbyid(proowner)='supabase_storage_admin') from pg_proc where oid=to_regprocedure('storage.foldername(text)'))")
[[ $v = t ]]
stage=app_tranche_exact_public_defaults
v=$(dbread "with owners as (select oid from pg_roles where rolname in ('postgres','supabase_admin')), grantees as (select oid from pg_roles where rolname in ('postgres','anon','authenticated','service_role')), rights(kind,priv) as (values ('r','SELECT'),('r','INSERT'),('r','UPDATE'),('r','DELETE'),('r','TRUNCATE'),('r','REFERENCES'),('r','TRIGGER'),('r','MAINTAIN'),('f','EXECUTE'),('S','USAGE'),('S','SELECT'),('S','UPDATE')), expected as (select o.oid owner,g.oid grantee,kind,priv,false grantable,o.oid grantor from owners o cross join grantees g cross join rights), actual as (select a.defaclrole owner,x.grantee,a.defaclobjtype::text kind,x.privilege_type priv,x.is_grantable grantable,x.grantor from pg_default_acl a cross join lateral aclexplode(a.defaclacl) x where a.defaclnamespace='public'::regnamespace and a.defaclrole in(select oid from owners) and a.defaclobjtype in ('r','f','S') ) select (select count(*) from actual)=96 and not exists((select * from expected except select * from actual) union all (select * from actual except select * from expected))")
[[ $v = t ]]
stage=app_tranche_policy_role_json_shape
v=$(dbread "select to_jsonb(array[0::oid]::bigint[])='[0]'::jsonb")
[[ $v = t ]]
stage=app_tranche_mail_pre
mail_count=null; peer_get empty; mail_count=0
app_preflight=true
stage=j59_stock_origin
[[ ${j59_stock_exact:-false} = true && ${app_preflight:-false} = true ]]
j59_stock_origin=$(app_psql -qAt -f - 2>/dev/null <<'J59_STOCK_SOURCE'
BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
SET LOCAL search_path=pg_catalog;
SET LOCAL statement_timeout='12s';
SET LOCAL lock_timeout='2s';
SET LOCAL timezone='UTC';
WITH b AS (
  SELECT c.* FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
  WHERE n.nspname='storage' AND c.relname='buckets' AND c.relkind='r'
), attrs AS (
  SELECT a.*,d.oid AS default_oid,pg_get_expr(d.adbin,d.adrelid,false) AS expr
  FROM b JOIN pg_attribute a ON a.attrelid=b.oid AND a.attnum>0
  LEFT JOIN pg_attrdef d ON d.adrelid=a.attrelid AND d.adnum=a.attnum
), expected(pos,n,t,nn,expr) AS (VALUES
 (1,'id','text',true,NULL::text),(2,'name','text',true,NULL),(3,'owner','uuid',false,NULL),
 (4,'created_at','timestamp with time zone',false,'now()'),(5,'updated_at','timestamp with time zone',false,'now()'),
 (6,'public','boolean',false,'false'),(7,'avif_autodetection','boolean',false,'false'),
 (8,'file_size_limit','bigint',false,NULL),(9,'allowed_mime_types','text[]',false,NULL),(10,'owner_id','text',false,NULL),
 (11,'type','storage.buckettype',true,'''STANDARD''::storage.buckettype'),
 (12,'versioning_status','text',true,'''DISABLED''::text'),(13,'lifecycle_configuration','jsonb',false,NULL),
 (14,'lifecycle_configuration_generation','uuid',false,NULL)
), tr AS (
 SELECT t.* FROM b JOIN pg_trigger t ON t.tgrelid=b.oid
), deps_procs AS (
 SELECT p.* FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
 WHERE n.nspname='storage' OR p.oid IN (SELECT tgfoid FROM tr)
), cons AS (
 SELECT c.* FROM pg_constraint c JOIN b ON b.oid=c.conrelid OR b.oid=c.confrelid
), ix AS (
 SELECT i.* FROM pg_index i JOIN b ON b.oid=i.indrelid
), rules AS (
 SELECT r.* FROM pg_rewrite r JOIN b ON b.oid=r.ev_class
), roots(cl,id) AS (
 SELECT 'pg_class'::regclass,b.oid FROM b
 UNION SELECT 'pg_attrdef'::regclass,default_oid FROM attrs WHERE default_oid IS NOT NULL
 UNION SELECT 'pg_trigger'::regclass,oid FROM tr
 UNION SELECT 'pg_constraint'::regclass,oid FROM cons
 UNION SELECT 'pg_class'::regclass,indexrelid FROM ix
 UNION SELECT 'pg_proc'::regclass,oid FROM deps_procs
 UNION SELECT 'pg_rewrite'::regclass,oid FROM rules
), deps AS (
 SELECT d.* FROM pg_depend d WHERE EXISTS(SELECT 1 FROM roots r WHERE r.cl=d.classid AND r.id=d.objid)
), inventory AS (
 SELECT jsonb_build_array(
    -- same disposable cluster only, OID identities intentionally retained
    (SELECT jsonb_agg(jsonb_build_array(oid,relname,relnamespace,reltype,reloftype,relowner,relam,relpersistence,relkind,relnatts,relchecks,relhasrules,relhastriggers,relrowsecurity,relforcerowsecurity,relreplident,relispartition,relacl,reloptions) ORDER BY oid) FROM b),
    (SELECT jsonb_agg(to_jsonb(a) ORDER BY attnum) FROM attrs a),
    (SELECT jsonb_agg(to_jsonb(t) ORDER BY oid) FROM tr t),
    (SELECT jsonb_agg(to_jsonb(p) ORDER BY oid) FROM deps_procs p),
    (SELECT jsonb_agg(to_jsonb(c) ORDER BY oid) FROM cons c),
    (SELECT jsonb_agg(to_jsonb(i) ORDER BY indexrelid) FROM ix i),
    (SELECT jsonb_agg(to_jsonb(r) ORDER BY oid) FROM rules r),
    (SELECT jsonb_agg(to_jsonb(d) ORDER BY classid,objid,objsubid,refclassid,refobjid,refobjsubid,deptype) FROM deps d)
 ) AS doc
), gate AS (
 SELECT
    (SELECT count(*)=1 FROM b)
    AND (SELECT count(*)=14 FROM attrs)
    AND NOT EXISTS(SELECT 1 FROM expected e LEFT JOIN attrs a ON a.attnum=e.pos
                   WHERE a.attnum IS NULL OR a.attisdropped OR a.attname::text<>e.n OR format_type(a.atttypid,a.atttypmod)<>e.t
                      OR a.attnotnull<>e.nn OR a.attidentity<>'' OR a.attgenerated<>''
                      OR a.expr IS DISTINCT FROM e.expr)
    AND EXISTS(SELECT 1 FROM cons c,b WHERE c.conrelid=b.oid AND c.contype='p' AND c.conkey=ARRAY[1]::smallint[] AND c.convalidated)
    AND EXISTS(SELECT 1 FROM ix i,b WHERE i.indrelid=b.oid AND i.indisunique AND i.indisvalid AND i.indisready
               AND i.indnkeyatts=1 AND i.indkey[0]=2 AND i.indpred IS NULL AND i.indexprs IS NULL)
    -- Source anchors 0037 and 0068 are before-row INSERT guards, 0079 adds after-row INSERT handling.
    -- The inventory verifies the complete actual trigger set AND bound routine definitions.
    AND EXISTS(SELECT 1 FROM tr WHERE NOT tgisinternal AND tgenabled='O' AND (tgtype::int & 7)=7)
    AND EXISTS(SELECT 1 FROM tr WHERE NOT tgisinternal AND tgenabled='O' AND (tgtype::int & 7)=5 AND (tgtype::int & 64)=0)
    AND NOT EXISTS(SELECT 1 FROM rules)
    AND NOT EXISTS(SELECT 1 FROM tr t LEFT JOIN deps_procs p ON p.oid=t.tgfoid WHERE p.oid IS NULL)
    AND current_database()='postgres' AND session_user='postgres' AND current_user='postgres'
    AND inet_client_addr() IS NULL AND current_schemas(false)=ARRAY['pg_catalog']::name[]
    AND current_setting('server_version_num')='170012' AND current_setting('TimeZone')='UTC'
    AS ok
)
SELECT CASE WHEN gate.ok THEN 'stock:'||encode(sha256(convert_to(inventory.doc::text,'UTF8')),'hex') ELSE 'HOLD' END FROM gate CROSS JOIN inventory;
ROLLBACK;
J59_STOCK_SOURCE
)
[[ $j59_stock_origin =~ ^stock:[0-9a-f]{64}$ ]]

j59_probe(){
[[ "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next" && -d "$GITHUB_WORKSPACE/next" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" ]]
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next" "$cid" "$w" "$j59_stock_origin" "$1" <<'J59_PINNED' 3>>"$r/j59-fixed-trace" >/dev/null 2>&1
import hashlib,os,sys,stat,importlib.util
from pathlib import Path
root=Path(sys.argv[1]);pins={'.github/hypou-j59/array_deparse.py': 'bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47', '.github/hypou-j59/bucket_runtime.py': '7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438', '.github/hypou-j59/control.py': '2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573', '.github/hypou-j59/correlated_deparse.py': '00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f', '.github/hypou-j59/exact_deparse.py': '9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc', '.github/hypou-j59/j51_exact_deparse.py': '952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7', '.github/hypou-j59/j53_exact_deparse.py': '8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b', '.github/hypou-j59/j54_exact_deparse.py': 'eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22', '.github/hypou-j59/j55_exact_deparse.py': '67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a', '.github/hypou-j59/j56_exact_deparse.py': '6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58', '.github/hypou-j59/j58_exact_deparse.py': '98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8', '.github/hypou-j59/j59-metadata-draft.json': '19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a', '.github/hypou-j59/j59-observed-adapter.py': '493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7', '.github/hypou-j59/j59_exact_deparse.py': '97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a', '.github/hypou-j59/launch.py': '8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b', '.github/hypou-j59/logical.py': '8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638', '.github/hypou-j59/physical.py': '3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232', '.github/hypou-j59/stock.py': '46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99', '.github/hypou-j59/stock_origin.sql': '6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363', 'supabase/migrations/20260905120000_security_hardening.sql': '67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809', 'supabase/migrations/20260905130000_fix_send_message_media_validation.sql': '33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60'}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
spec=importlib.util.spec_from_file_location('j59_start',pkg/'launch.py')
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
out=m.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4].encode("ascii")+bytes([10]),sys.argv[5])
ck(sys.argv[5] in ('early','late'))
ck(type(out) is tuple and out==(('early',) if sys.argv[5]=='early' else (136,137)))
ck(all(type(i) is (str if sys.argv[5]=='early' else int) for i in out))
J59_PINNED
}
stage=j59_early_preflight
j59_probe early
[[ $app_prefix_last_verified = 0 && $app_prefix_attempted = 0 && $app_prefix_committed = 0 && $app_sources_verified = true && $app_preflight = true && ${j59_stock_exact:-false} = true ]]
j59_transport_complete=true

# Read metadata only, fixed names and bounded response. This sterile tranche
# verifies stock default ACL, platform fingerprints and new object ownership;
# it does not claim effective ACL parity for newly created app objects.
# No catalog data leaves
# the runner; the helper validates it locally and emits no dynamic diagnostics.
app_catalog(){
  app_psql -At -c "
    with tbl as (
      select c.oid,c.relname,c.relowner,c.relrowsecurity,c.relforcerowsecurity,c.relkind
      from pg_class c join pg_namespace n on n.oid=c.relnamespace
      where n.nspname='public' and c.relname in ('profiles','user_categories','items','item_images','swipes','matches','conversations','messages')
    ), pol as (
      select t.relname as \"table\",p.polname name,p.polcmd cmd,p.polpermissive permissive,p.polroles::bigint[] roles,pg_get_expr(p.polqual,p.polrelid) \"using\",pg_get_expr(p.polwithcheck,p.polrelid) \"check\" from pg_policy p join tbl t on t.oid=p.polrelid
    ), storpol as (
      select 'objects' as \"table\",p.polname name,p.polcmd cmd,p.polpermissive permissive,p.polroles::bigint[] roles,pg_get_expr(p.polqual,p.polrelid) \"using\",pg_get_expr(p.polwithcheck,p.polrelid) \"check\" from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname in ('Avatar images are publicly accessible','Users can upload own avatar','Users can update own avatar','Users can delete own avatar','Item images are publicly accessible','Users can upload item images','Users can update item images','Users can delete item images')
    )
    select jsonb_build_object(
      'owner',current_user,
      'tables',coalesce((select jsonb_agg(jsonb_build_object('table',relname,'owner',pg_get_userbyid(relowner),'rls',relrowsecurity,'force',relforcerowsecurity,'kind',relkind)) from tbl),'[]'),
      'columns',coalesce((select jsonb_agg(jsonb_build_object('table',t.relname,'column',a.attname,'type',format_type(a.atttypid,a.atttypmod),'notnull',a.attnotnull,'default',pg_get_expr(d.adbin,d.adrelid))) from tbl t join pg_attribute a on a.attrelid=t.oid left join pg_attrdef d on d.adrelid=t.oid and d.adnum=a.attnum where a.attnum>0 and not a.attisdropped),'[]'),
      'policies',coalesce((select jsonb_agg(to_jsonb(pol)) from pol),'[]'),
      'storage_policies',coalesce((select jsonb_agg(to_jsonb(storpol)) from storpol),'[]'),
      'constraints',coalesce((select jsonb_agg(jsonb_build_object('table',t.relname,'kind',c.contype,'keys',array(select a.attname from unnest(c.conkey) with ordinality k(num,ord) join pg_attribute a on a.attrelid=c.conrelid and a.attnum=k.num order by k.ord),'target_schema',ns.nspname,'target_table',rc.relname,'target_keys',array(select a.attname from unnest(c.confkey) with ordinality k(num,ord) join pg_attribute a on a.attrelid=c.confrelid and a.attnum=k.num order by k.ord),'delete',case when c.contype='f' then c.confdeltype::text end,'valid',c.convalidated,'deferred',c.condeferrable or c.condeferred)) from tbl t join pg_constraint c on c.conrelid=t.oid left join pg_class rc on rc.oid=c.confrelid left join pg_namespace ns on ns.oid=rc.relnamespace),'[]'),
      'indexes',coalesce((select jsonb_agg(jsonb_build_object('table',t.relname,'name',ic.relname,'valid',i.indisvalid,'ready',i.indisready,'method',am.amname,'simple',i.indexprs is null and i.indpred is null,'unique',i.indisunique,'column_count',i.indnatts,'column',a.attname)) from tbl t join pg_index i on i.indrelid=t.oid join pg_class ic on ic.oid=i.indexrelid join pg_am am on am.oid=ic.relam left join pg_attribute a on a.attrelid=t.oid and a.attnum=i.indkey[0]),'[]'),
      'functions',coalesce((select jsonb_agg(jsonb_build_object('name',p.proname,'language',l.lanname,'returns',format_type(p.prorettype,null),'nargs',p.pronargs,'security',p.prosecdef,'volatility',p.provolatile,'owner',pg_get_userbyid(p.proowner),'settings',p.proconfig,'args',oidvectortypes(p.proargtypes),'body',p.prosrc)) from pg_proc p join pg_namespace n on n.oid=p.pronamespace join pg_language l on l.oid=p.prolang where n.nspname='public' and p.proname in ('handle_new_user','update_updated_at_column','is_item_owner','is_match_participant','is_conversation_participant')),'[]'),
      'triggers',coalesce((select jsonb_agg(jsonb_build_object('name',g.tgname,'schema',n.nspname,'table',c.relname,'type',g.tgtype,'function',p.proname,'enabled',g.tgenabled,'ordinary',not g.tgisinternal and g.tgconstraint=0 and g.tgqual is null and g.tgnargs=0,'function_schema',pn.nspname)) from pg_trigger g join pg_class c on c.oid=g.tgrelid join pg_namespace n on n.oid=c.relnamespace join pg_proc p on p.oid=g.tgfoid join pg_namespace pn on pn.oid=p.pronamespace where not g.tgisinternal and ((g.tgrelid in (select oid from tbl)) or (g.tgrelid='auth.users'::regclass and g.tgname='on_auth_user_created'))),'[]'),
      'buckets',coalesce((select jsonb_agg(jsonb_build_object('id',id,'name',name,'public',public) order by id) from storage.buckets),'[]'),
      'publication',coalesce((select jsonb_agg(n.nspname||'.'||c.relname order by n.nspname,c.relname) from pg_publication_rel r join pg_publication p on p.oid=r.prpubid join pg_class c on c.oid=r.prrelid join pg_namespace n on n.oid=c.relnamespace where p.pubname='supabase_realtime'),'[]')
    )" 2>/dev/null
}
verify_app_public_sequences_empty(){
  local v
  stage=app_prefix_public_sequences_empty
  v=$(dbread "select not exists(select 1 from pg_class c join pg_namespace n on n.oid=c.relnamespace where n.nspname='public' and c.relkind='S')") || return 1
  [[ $v = t ]]
}
verify_app_post(){
  local phase="$1" v scope metadata label
  case "$phase" in 1|3) scope="app_post$phase";; *) return 1;; esac
  app_post_pair=false; app_post_workers=false; app_post_base=false; app_post_catalogs=false; app_post_metadata=false; app_post_rows=false; app_post_mail=false; app_post_tcp_empty=null; app_post_active=true
  verify_app_sterile_pair "$scope" || return 1
  app_post_pair=true
  verify_app_workers_off "$scope" || return 1
  verify_app_no_pgnet || return 1
  verify_app_no_pgcron || return 1
  verify_app_public_sequences_empty || return 1
  app_post_workers=true
  verify_app_base_unchanged "$scope" || return 1
  app_post_base=true
  verify_app_preserved_catalogs "$scope" || return 1
  app_post_catalogs=true
  stage="${scope}_metadata_query"
  metadata=$(app_catalog) || return 1
  stage="${scope}_metadata_size"
  [[ ${#metadata} -le 131072 ]] || return 1
  stage="${scope}_metadata_check"
  if ! label=$(printf '%s' "$metadata" | python3 -I -B .github/hypou-disposable-backend/j44-app-check.py metadata "$phase" 2>/dev/null); then
    case "$label" in metadata_input|metadata_owner|metadata_tables|metadata_columns|metadata_public_policies|metadata_storage_policies|metadata_constraints|metadata_indexes|metadata_functions|metadata_triggers|metadata_buckets|metadata_publication) stage="${scope}_$label";; esac
    return 1
  fi
  [[ -z $label ]] || return 1
  unset metadata
  app_post_metadata=true
  stage="${scope}_app_rows_empty"
  if [[ $phase = 1 ]]; then
    v=$(dbread "select count(*)=0 from public.profiles") || return 1
  elif [[ $phase = 3 ]]; then
    v=$(dbread "select (select count(*) from public.profiles)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.items)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.messages)=0") || return 1
  else return 1; fi
  [[ $v = t ]] || return 1
  app_post_rows=true
  stage="${scope}_mail_empty"
  mail_count=null; peer_get empty || return 1; mail_count=0
  app_post_mail=true; app_post_active=false
}
# For exactly reviewed ordinals without source transaction boundaries, use
# one transaction per file; never a combined or cross-file transaction.
mark_prefix(){
  local ordinal="$1" next="$2" offset
  [[ $ordinal =~ ^([1-9]|[12][0-9]|[3-9][0-9]|10[0-9]|11[0-9]|12[0-9]|13[0-5])$ && $next =~ ^[ACVO]$ ]] || return 1
  offset=$((ordinal-1))
  case "${app_prefix_states:offset:1}$next" in -A|AC|CV|-O) ;; *) return 1;; esac
  app_prefix_states="${app_prefix_states:0:offset}$next${app_prefix_states:offset+1}"
  [[ ${#app_prefix_states} = 135 ]] || return 1
}
stage=app_ordinal1_exact_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_public_sequences_empty
stage=app_ordinal1_exact_file
app_replay_attempted=true
mark_prefix 1 A
app_psql --single-transaction -f - < supabase/migrations/20260222031506_.sql >/dev/null 2>&1
mark_prefix 1 C
app_any=true; app_1_applied=true
stage=app_ordinal1_metadata
verify_app_post 1
mark_prefix 1 V; mark_prefix 2 O
app_1_post=true; app_2_omitted=true; app_prefix_last_verified=2
stage=app_ordinal3_exact_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_public_sequences_empty
stage=app_ordinal3_exact_file
mark_prefix 3 A
app_psql --single-transaction -f - < supabase/migrations/20260222065619_.sql >/dev/null 2>&1
mark_prefix 3 C
app_3_applied=true
stage=app_ordinal3_metadata
verify_app_post 3
mark_prefix 3 V; mark_prefix 4 O
app_3_post=true; app_4_omitted=true; app_tranche_verified=true
app_prefix_last_verified=4

app_prefix_catalog(){
  local phase="$1" observed site_settings_empty
  case "$phase" in
    60|62|64|66|72|74|76|78|80|82|84|86|88|90|92|94|96|98|102|104|106|108|109|110|111|112|113|114|115|116|117|118|119|120|121|122|123|124|125|126|127|128|129|130|131|132|133|134|135)
      observed=$(app_psql -At -c "select count(*)=0 from public.site_settings") || return 1
      case "$observed" in t) site_settings_empty=true;; f) site_settings_empty=false;; *) return 1;; esac;;
    3|5|7|16|20|22|24|26|28|30|32|34|36|38|40|44|46|48|52|54|56|58) site_settings_empty=null;;
    *) return 1;;
  esac
  app_psql -At -c "
    with tbl as (
      select c.oid,c.relname,c.relowner,c.relrowsecurity,c.relforcerowsecurity,c.relkind,c.relreplident,c.relacl
      from pg_class c join pg_namespace n on n.oid=c.relnamespace
      where n.nspname='public' and c.relname in ('acquisition_attribution', 'admin_audit_logs', 'ai_validation_throttle', 'beta_testers', 'blocked_users', 'call_sessions', 'conversation_archives', 'conversation_hype_states', 'conversations', 'device_tokens', 'favorites', 'incident_updates', 'item_images', 'item_videos', 'items', 'marketing_spend', 'match_items', 'matches', 'messages', 'notifications', 'nps_responses', 'observability_events', 'product_events', 'profiles', 'ratings', 'reports', 'site_settings', 'swipes', 'system_incidents', 'uptime_checks', 'user_app_presence', 'user_categories', 'user_roles', 'user_suspensions', 'video_likes', 'waitlist')
    ), pol as (
      select t.relname as \"table\",p.polname name,p.polcmd cmd,p.polpermissive permissive,array(select case when role_oid=0 then 'PUBLIC' else pg_get_userbyid(role_oid)::text end from unnest(p.polroles) as policy_role(role_oid) order by role_oid) roles,pg_get_expr(p.polqual,p.polrelid) \"using\",pg_get_expr(p.polwithcheck,p.polrelid) \"check\" from pg_policy p join tbl t on t.oid=p.polrelid
    ), storpol as (
      select 'objects' as \"table\",p.polname name,p.polcmd cmd,p.polpermissive permissive,array(select case when role_oid=0 then 'PUBLIC' else pg_get_userbyid(role_oid)::text end from unnest(p.polroles) as policy_role(role_oid) order by role_oid) roles,pg_get_expr(p.polqual,p.polrelid) \"using\",pg_get_expr(p.polwithcheck,p.polrelid) \"check\" from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname in ('Anyone can view item videos storage', 'Authenticated users can upload chat media', 'Authenticated users can upload item videos', 'Avatar images are publicly accessible', 'Item images are publicly accessible', 'Public can view chat media', 'Users can delete item images', 'Users can delete own avatar', 'Users can delete own chat media', 'Users can delete own item videos', 'Users can update item images', 'Users can update own avatar', 'Users can update own chat media', 'Users can update own item videos', 'Users can upload item images', 'Users can upload own avatar', 'Users can upload own chat media', 'Users can upload own item videos')
    ), bounded_payload as (
    select jsonb_build_object(
      'owner',current_user,
      'siteSettingsEmpty',$site_settings_empty::boolean,
      'enumTypes',coalesce((select jsonb_agg(jsonb_build_object('schema',n.nspname,'name',t.typname,'owner',pg_get_userbyid(t.typowner),'labels',array(select e.enumlabel::text from pg_enum e where e.enumtypid=t.oid order by e.enumsortorder))) from pg_type t join pg_namespace n on n.oid=t.typnamespace where n.nspname='public' and t.typname='app_role' and t.typtype='e'),'[]'),
      'tables',coalesce((select jsonb_agg(jsonb_build_object('table',relname,'owner',pg_get_userbyid(relowner),'rls',relrowsecurity,'force',relforcerowsecurity,'kind',relkind,'replica_identity',relreplident,'comment',obj_description(oid,'pg_class'),'aclRows',coalesce((select jsonb_agg(jsonb_build_object('grantee',case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee)::text end,'grantor',pg_get_userbyid(a.grantor),'privilege',a.privilege_type,'isGrantable',a.is_grantable)) from aclexplode(relacl) a),'[]'))) from tbl),'[]'),
      'identitySequences',coalesce((select jsonb_agg(jsonb_build_object('name',sc.relname,'kind',sc.relkind,'schema',sn.nspname,'owner',pg_get_userbyid(sc.relowner),'dataType',format_type(seq.seqtypid,null),'start',seq.seqstart,'increment',seq.seqincrement,'minimum',seq.seqmin,'maximum',seq.seqmax,'cache',seq.seqcache,'cycle',seq.seqcycle,'dependency',(select case when count(*)=1 and bool_and(d.objsubid=0 and d.refobjsubid>0) then jsonb_agg(jsonb_build_object('schema',dn.nspname,'table',dc.relname,'column',da.attname,'type',d.deptype))->0 else null end from pg_depend d left join pg_class dc on dc.oid=d.refobjid left join pg_namespace dn on dn.oid=dc.relnamespace left join pg_attribute da on da.attrelid=dc.oid and da.attnum=d.refobjsubid and not da.attisdropped where d.classid='pg_class'::regclass and d.objid=sc.oid and d.refclassid='pg_class'::regclass),'aclRows',coalesce((select jsonb_agg(jsonb_build_object('grantee',case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee)::text end,'grantor',pg_get_userbyid(a.grantor),'privilege',a.privilege_type,'isGrantable',a.is_grantable)) from aclexplode(sc.relacl) a),'[]'))) from pg_class sc join pg_namespace sn on sn.oid=sc.relnamespace left join pg_sequence seq on seq.seqrelid=sc.oid where sn.nspname='public' and sc.relkind='S'),'[]'),
      'columns',coalesce((select jsonb_agg(jsonb_build_object('table',t.relname,'column',a.attname,'type',format_type(a.atttypid,a.atttypmod),'notnull',a.attnotnull,'identity',a.attidentity::text,'default',pg_get_expr(d.adbin,d.adrelid))) from tbl t join pg_attribute a on a.attrelid=t.oid left join pg_attrdef d on d.adrelid=t.oid and d.adnum=a.attnum where a.attnum>0 and not a.attisdropped),'[]'),
      'policies',coalesce((select jsonb_agg(to_jsonb(pol)) from pol),'[]'),
      'storage_policies',coalesce((select jsonb_agg(to_jsonb(storpol)) from storpol),'[]'),
      'constraints',coalesce((select jsonb_agg(jsonb_build_object('table',t.relname,'kind',c.contype,'name',c.conname,'keys',array(select a.attname from unnest(c.conkey) with ordinality k(num,ord) join pg_attribute a on a.attrelid=c.conrelid and a.attnum=k.num order by k.ord),'target_schema',ns.nspname,'target_table',rc.relname,'target_keys',array(select a.attname from unnest(c.confkey) with ordinality k(num,ord) join pg_attribute a on a.attrelid=c.confrelid and a.attnum=k.num order by k.ord),'delete',case when c.contype='f' then c.confdeltype::text end,'valid',c.convalidated,'deferrable',c.condeferrable,'deferred',c.condeferred,'update',case when c.contype='f' then c.confupdtype::text end,'match',case when c.contype='f' then c.confmatchtype::text end,'expression',case when c.contype='c' then pg_get_expr(c.conbin,c.conrelid) end)) from tbl t join pg_constraint c on c.conrelid=t.oid left join pg_class rc on rc.oid=c.confrelid left join pg_namespace ns on ns.oid=rc.relnamespace),'[]'),
      'globalNamedConstraints',coalesce((select jsonb_agg(jsonb_build_object('schema',n.nspname,'table',t.relname,'name',c.conname)) from pg_constraint c join pg_namespace n on n.oid=c.connamespace left join pg_class t on t.oid=c.conrelid where c.conname in ('conversations_match_id_key','ratings_unique_per_rater_match')),'[]'),
      'indexes',coalesce((select jsonb_agg(jsonb_build_object('table',t.relname,'name',ic.relname,'valid',i.indisvalid,'ready',i.indisready,'method',am.amname,'simple',i.indexprs is null and i.indpred is null,'predicate',pg_get_expr(i.indpred,i.indrelid),'expressions',pg_get_expr(i.indexprs,i.indrelid),'unique',i.indisunique,'column_count',i.indnatts,'keyCount',i.indnkeyatts,'attributeCount',i.indnatts,'keyOptions',array(select k.opt::integer from unnest(i.indoption::smallint[]) with ordinality k(opt,ord) order by k.ord),'column',a.attname,'keys',array(select ka.attname from unnest(i.indkey::smallint[]) with ordinality k(num,ord) left join pg_attribute ka on ka.attrelid=t.oid and ka.attnum=k.num order by k.ord))) from tbl t join pg_index i on i.indrelid=t.oid join pg_class ic on ic.oid=i.indexrelid join pg_am am on am.oid=ic.relam left join pg_attribute a on a.attrelid=t.oid and a.attnum=i.indkey[0]),'[]'),
      'functions',coalesce((select jsonb_agg(jsonb_build_object('oid',p.oid::bigint,'name',p.proname,'language',l.lanname,'returns',format_type(p.prorettype,null),'nargs',p.pronargs,'security',p.prosecdef,'volatility',p.provolatile,'owner',pg_get_userbyid(p.proowner),'settings',p.proconfig,'args',oidvectortypes(p.proargtypes),'body',p.prosrc,'aclRows',coalesce((select jsonb_agg(jsonb_build_object('grantee',case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee)::text end,'grantor',pg_get_userbyid(a.grantor),'privilege',a.privilege_type,'isGrantable',a.is_grantable)) from aclexplode(p.proacl) a),'[]'),'proretset',p.proretset,'defaultCount',p.pronargdefaults,'defaults',pg_get_expr(p.proargdefaults,0),'inputArguments',coalesce((select jsonb_agg(jsonb_build_object('name',p.proargnames[k.ord::int],'type',format_type(k.typ,null),'mode',coalesce(p.proargmodes[k.ord::int],'i')) order by k.ord) from unnest(coalesce(p.proallargtypes,p.proargtypes::oid[])) with ordinality k(typ,ord)),'[]'))) from pg_proc p join pg_namespace n on n.oid=p.pronamespace join pg_language l on l.oid=p.prolang where n.nspname='public' and p.proname in ('accept_match', 'admin_set_user_suspension', 'audit_staff_mutation', 'cancel_match', 'check_for_match', 'check_trade_completion', 'confirm_trade_delivery', 'create_conversation_on_accept', 'create_proposal', 'deactivate_items_on_trade_completion', 'enforce_call_sessions_update_guard', 'enforce_item_value_lock', 'enforce_match_items_limit', 'enforce_matches_update_guard', 'enforce_messages_update_guard', 'enforce_profiles_update_guard', 'enforce_rating_integrity', 'expire_ringing_calls', 'get_my_matches', 'get_user_ratings_with_items', 'get_waitlist_position', 'handle_new_user', 'handle_trade_completion', 'has_role', 'increment_video_view', 'is_conversation_blocked', 'is_conversation_participant', 'is_item_owner', 'is_match_participant', 'is_staff', 'is_user_suspended', 'mark_waitlist_conversion', 'nearby_items', 'notify_call_ended', 'notify_on_match', 'notify_on_trade_confirmed', 'notify_push', 'recommended_items', 'record_database_uptime_check', 'record_profile_signup_event', 'register_beta_tester', 'reject_match', 'reject_suspended_user_action', 'set_app_presence', 'soft_delete_item', 'soft_delete_message', 'toggle_video_like', 'tr_push_call_ringing', 'tr_push_match_accepted', 'tr_push_missed_call', 'tr_push_new_message', 'tr_push_new_proposal', 'update_updated_at_column')),'[]'),
      'triggers',coalesce((select jsonb_agg(jsonb_build_object('name',g.tgname,'schema',n.nspname,'table',c.relname,'type',g.tgtype,'function',p.proname,'enabled',g.tgenabled,'ordinary',not g.tgisinternal and g.tgconstraint=0 and g.tgqual is null and g.tgnargs=0,'function_schema',pn.nspname)) from pg_trigger g join pg_class c on c.oid=g.tgrelid join pg_namespace n on n.oid=c.relnamespace join pg_proc p on p.oid=g.tgfoid join pg_namespace pn on pn.oid=p.pronamespace where not g.tgisinternal and ((g.tgrelid in (select oid from tbl)) or (g.tgrelid='auth.users'::regclass and g.tgname='on_auth_user_created'))),'[]'),
      'buckets',coalesce((select jsonb_agg(jsonb_build_object('id',id,'name',name,'public',public) order by id) from storage.buckets),'[]'),
      'views',coalesce((select jsonb_agg(jsonb_build_object('schema',n.nspname,'name',c.relname,'owner',pg_get_userbyid(c.relowner),'kind',c.relkind,'columns',coalesce((select jsonb_agg(jsonb_build_object('name',a.attname,'type',format_type(a.atttypid,a.atttypmod)) order by a.attnum) from pg_attribute a where a.attrelid=c.oid and a.attnum>0 and not a.attisdropped),'[]'),'reloptions',c.reloptions,'columnACLsEmpty',not exists(select 1 from pg_attribute a where a.attrelid=c.oid and a.attnum>0 and not a.attisdropped and a.attacl is not null),'definition',pg_get_viewdef(c.oid,true),'aclRows',coalesce((select jsonb_agg(jsonb_build_object('grantee',case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee)::text end,'grantor',pg_get_userbyid(a.grantor),'privilege',a.privilege_type,'isGrantable',a.is_grantable)) from aclexplode(c.relacl) a),'[]'))) from pg_class c join pg_namespace n on n.oid=c.relnamespace where n.nspname='public' and c.relkind in ('v','m') and c.relname in ('acquisition_attribution', 'admin_audit_logs', 'ai_validation_throttle', 'beta_testers', 'blocked_users', 'call_sessions', 'conversation_archives', 'conversation_hype_states', 'conversations', 'device_tokens', 'favorites', 'incident_updates', 'item_images', 'item_videos', 'items', 'marketing_spend', 'match_items', 'matches', 'messages', 'notifications', 'nps_responses', 'observability_events', 'product_events', 'profiles', 'public_profiles', 'ratings', 'reports', 'site_settings', 'swipes', 'system_incidents', 'uptime_checks', 'user_app_presence', 'user_categories', 'user_roles', 'user_suspensions', 'video_likes', 'waitlist')),'[]'),
      'publication',coalesce((select jsonb_agg(n.nspname||'.'||c.relname order by n.nspname,c.relname) from pg_publication_rel r join pg_publication p on p.oid=r.prpubid join pg_class c on c.oid=r.prrelid join pg_namespace n on n.oid=c.relnamespace where p.pubname='supabase_realtime'),'[]')
    ) as metadata
    )
    select case when octet_length(metadata::text)<=393216 then metadata::text else '__HYPOU_METADATA_OVERSIZE__' end from bounded_payload" 2>/dev/null
}

# Every executed original is checked at a fresh sterile checkpoint. Exact
# reviewed omissions make no DDL/data change and retain canonical order.
verify_prefix_empty(){
  local phase="$1" v
  stage=app_prefix_rows_empty
  case "$phase" in
    1) v=$(dbread "select (select count(*) from public.profiles)=0") || return 1;;
    3) v=$(dbread "select (select count(*) from public.conversations)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0") || return 1;;
    5) v=$(dbread "select (select count(*) from public.conversations)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0") || return 1;;
    7) v=$(dbread "select (select count(*) from public.conversations)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0") || return 1;;
    16) v=$(dbread "select (select count(*) from public.conversations)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0") || return 1;;
    20) v=$(dbread "select (select count(*) from public.conversations)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0") || return 1;;
    22) v=$(dbread "select (select count(*) from public.conversations)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0") || return 1;;
    24) v=$(dbread "select (select count(*) from public.conversations)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.video_likes)=0") || return 1;;
    26) v=$(dbread "select (select count(*) from public.conversations)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.video_likes)=0") || return 1;;
    28) v=$(dbread "select (select count(*) from public.conversations)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.video_likes)=0") || return 1;;
    30) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.video_likes)=0") || return 1;;
    32) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.video_likes)=0") || return 1;;
    34) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.video_likes)=0") || return 1;;
    36) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.video_likes)=0") || return 1;;
    38) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.video_likes)=0") || return 1;;
    40) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.video_likes)=0") || return 1;;
    44) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.video_likes)=0") || return 1;;
    46) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    48) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    52) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    54) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    56) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    58) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    60) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    62) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    64) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    66) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    72) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    74) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    76) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    78) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    80) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    82) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    84) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    86) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    88) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    90) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    92) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    94) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    96) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    98) v=$(dbread "select (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    102) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    104) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    106) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    108) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    109) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    110) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    111) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    112) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    113) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    114) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    115) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    116) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    117) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    118) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    119) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    120) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    121) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    122) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    123) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    124) v=$(dbread "select (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.observability_events)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    125) v=$(dbread "select (select count(*) from public.acquisition_attribution)=0 and (select count(*) from public.admin_audit_logs)=0 and (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.marketing_spend)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.nps_responses)=0 and (select count(*) from public.observability_events)=0 and (select count(*) from public.product_events)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    126) v=$(dbread "select (select count(*) from public.acquisition_attribution)=0 and (select count(*) from public.admin_audit_logs)=0 and (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.marketing_spend)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.nps_responses)=0 and (select count(*) from public.observability_events)=0 and (select count(*) from public.product_events)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.user_suspensions)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    127) v=$(dbread "select (select count(*) from public.acquisition_attribution)=0 and (select count(*) from public.admin_audit_logs)=0 and (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.marketing_spend)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.nps_responses)=0 and (select count(*) from public.observability_events)=0 and (select count(*) from public.product_events)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.user_suspensions)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    128) v=$(dbread "select (select count(*) from public.acquisition_attribution)=0 and (select count(*) from public.admin_audit_logs)=0 and (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.marketing_spend)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.nps_responses)=0 and (select count(*) from public.observability_events)=0 and (select count(*) from public.product_events)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.user_suspensions)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    129) v=$(dbread "select (select count(*) from public.acquisition_attribution)=0 and (select count(*) from public.admin_audit_logs)=0 and (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.marketing_spend)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.nps_responses)=0 and (select count(*) from public.observability_events)=0 and (select count(*) from public.product_events)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.user_suspensions)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
    130|131|132|133|134|135) v=$(dbread "select (select count(*) from public.acquisition_attribution)=0 and (select count(*) from public.admin_audit_logs)=0 and (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.marketing_spend)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.nps_responses)=0 and (select count(*) from public.observability_events)=0 and (select count(*) from public.product_events)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.user_suspensions)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0") || return 1;;
*) return 1;;
  esac
  [[ $v = t ]]
}
# Raw JSON shape is unchanged; bounded SQL response never returns oversized
# metadata, and this independent C-locale byte measurement rejects any oversized
# or sentinel response before the unchanged model comparator.
verify_prefix_payload_size(){
  local payload="$1" bytes
  [[ $payload != __HYPOU_METADATA_OVERSIZE__ ]] || return 1
  bytes=$(printf '%s' "$payload" | LC_ALL=C wc -c) || return 1
  [[ $bytes =~ ^[0-9]+$ && $bytes -le 393216 ]]
}
verify_prefix_checkpoint(){
  local phase="$1" metadata label
  stage=app_prefix_sterile_pair
  verify_app_sterile_pair || return 1
  stage=app_prefix_workers
  verify_app_workers_off || return 1
  verify_app_no_pgnet || return 1
  verify_app_no_pgcron || return 1
  stage=app_prefix_base
  verify_app_base_unchanged || return 1
  stage=app_prefix_preserved_catalogs
  verify_app_preserved_catalogs || return 1
  stage=app_prefix_publication_shape
  [[ $(dbread "select exists(select 1 from pg_publication where pubname='supabase_realtime' and not puballtables) and not exists(select 1 from pg_publication_rel r join pg_publication p on p.oid=r.prpubid where p.pubname='supabase_realtime' and (r.prqual is not null or r.prattrs is not null)) and not exists(select 1 from pg_publication_namespace r join pg_publication p on p.oid=r.pnpubid where p.pubname='supabase_realtime')") = t ]] || return 1
  stage=app_prefix_metadata_query
  metadata=$(app_prefix_catalog "$phase") || return 1
  stage=app_prefix_metadata_size
  verify_prefix_payload_size "$metadata" || return 1
  stage=app_prefix_metadata_compare
  if ! label=$(printf '%s' "$metadata" | python3 -I -B .github/hypou-disposable-backend/j58-observed-adapter.py .github/hypou-disposable-backend/j58-expected-metadata.json "$phase" 2>/dev/null); then
    case "$label" in metadata_load|metadata_tables|metadata_columns|metadata_policies|metadata_constraints|metadata_global_constraints|metadata_indexes|metadata_functions|metadata_triggers|metadata_buckets|metadata_publication|metadata_site_settings|metadata_enums|metadata_views|metadata_exact) stage="app_prefix_$label";; esac
    return 1
  fi
  [[ $label = metadata_exact ]] || return 1
  unset metadata
  verify_prefix_empty "$phase" || return 1
  stage=app_prefix_mail_empty
  mail_count=null; peer_get empty || return 1; mail_count=0
}
# State string positions 1..135 correspond to fixed reviewed receipts:
# - untouched, A attempted, C committed, V metadata verified, O omitted.

verify_prefix_pre(){
  local phase="$1"
  stage=app_prefix_pre_sterile_pair
  verify_app_sterile_pair || return 1
  stage=app_prefix_pre_workers
  verify_app_workers_off || return 1
  verify_app_no_pgnet || return 1
  verify_app_no_pgcron || return 1
  stage=app_prefix_pre_base
  verify_app_base_unchanged || return 1
  stage=app_prefix_pre_catalogs
  verify_app_preserved_catalogs || return 1
  verify_prefix_empty "$phase" || return 1
  stage=app_prefix_pre_mail
  mail_count=null; peer_get empty || return 1; mail_count=0
}
[[ $app_prefix_states = VOVO----------------------------------------------------------------------------------------------------------------------------------- ]]
stage=app_prefix_initial_checkpoint
verify_prefix_checkpoint 3
stage=app_prefix_ordinal_5_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 4 ]]
verify_prefix_pre 3
stage=app_prefix_ordinal_5_file
mark_prefix 5 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260222070127_.sql >/dev/null 2>&1
mark_prefix 5 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_5_post
verify_prefix_checkpoint 5
mark_prefix 5 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=5
stage=app_prefix_ordinal_6_omitted
[[ $app_prefix_last_verified = 5 ]]
mark_prefix 6 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=6
stage=app_prefix_ordinal_7_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 6 ]]
verify_prefix_pre 5
stage=app_prefix_ordinal_7_file
mark_prefix 7 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260222071428_.sql >/dev/null 2>&1
mark_prefix 7 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_7_post
verify_prefix_checkpoint 7
mark_prefix 7 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=7
stage=app_prefix_ordinal_8_omitted
[[ $app_prefix_last_verified = 7 ]]
mark_prefix 8 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=8
stage=app_prefix_ordinal_9_omitted
[[ $app_prefix_last_verified = 8 ]]
# Historical fixed DML omitted; prove required sterile tables still empty.
verify_prefix_empty 7
verify_app_base_unchanged
mark_prefix 9 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=9
stage=app_prefix_ordinal_10_omitted
[[ $app_prefix_last_verified = 9 ]]
mark_prefix 10 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=10
stage=app_prefix_ordinal_11_omitted
[[ $app_prefix_last_verified = 10 ]]
# Historical fixed DML omitted; prove required sterile tables still empty.
verify_prefix_empty 7
verify_app_base_unchanged
mark_prefix 11 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=11
stage=app_prefix_ordinal_12_omitted
[[ $app_prefix_last_verified = 11 ]]
mark_prefix 12 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=12
stage=app_prefix_ordinal_13_omitted
[[ $app_prefix_last_verified = 12 ]]
# Historical fixed DML omitted; prove required sterile tables still empty.
verify_prefix_empty 7
verify_app_base_unchanged
mark_prefix 13 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=13
stage=app_prefix_ordinal_14_omitted
[[ $app_prefix_last_verified = 13 ]]
# Historical fixed DML omitted; prove required sterile tables still empty.
verify_prefix_empty 7
verify_app_base_unchanged
mark_prefix 14 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=14
stage=app_prefix_ordinal_15_omitted
[[ $app_prefix_last_verified = 14 ]]
mark_prefix 15 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=15
stage=app_prefix_ordinal_16_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 15 ]]
verify_prefix_pre 7
stage=app_prefix_ordinal_16_file
mark_prefix 16 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260225215029_.sql >/dev/null 2>&1
mark_prefix 16 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_16_post
verify_prefix_checkpoint 16
mark_prefix 16 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=16
stage=app_prefix_ordinal_17_omitted
[[ $app_prefix_last_verified = 16 ]]
mark_prefix 17 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=17
stage=app_prefix_ordinal_18_omitted
[[ $app_prefix_last_verified = 17 ]]
# Historical fixed DML omitted; prove required sterile tables still empty.
verify_prefix_empty 16
verify_app_base_unchanged
mark_prefix 18 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=18
stage=app_prefix_ordinal_19_omitted
[[ $app_prefix_last_verified = 18 ]]
mark_prefix 19 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=19
stage=app_prefix_ordinal_20_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 19 ]]
verify_prefix_pre 16
stage=app_prefix_ordinal_20_file
mark_prefix 20 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260303215959_.sql >/dev/null 2>&1
mark_prefix 20 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_20_post
verify_prefix_checkpoint 20
mark_prefix 20 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=20
stage=app_prefix_ordinal_21_omitted
[[ $app_prefix_last_verified = 20 ]]
mark_prefix 21 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=21
stage=app_prefix_ordinal_22_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 21 ]]
verify_prefix_pre 20
stage=app_prefix_ordinal_22_file
mark_prefix 22 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260308203215_.sql >/dev/null 2>&1
mark_prefix 22 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_22_post
verify_prefix_checkpoint 22
mark_prefix 22 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=22
stage=app_prefix_ordinal_23_omitted
[[ $app_prefix_last_verified = 22 ]]
mark_prefix 23 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=23
stage=app_prefix_ordinal_24_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 23 ]]
verify_prefix_pre 22
stage=app_prefix_ordinal_24_file
mark_prefix 24 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260308203712_.sql >/dev/null 2>&1
mark_prefix 24 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_24_post
verify_prefix_checkpoint 24
mark_prefix 24 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=24
stage=app_prefix_ordinal_25_omitted
[[ $app_prefix_last_verified = 24 ]]
mark_prefix 25 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=25
stage=app_prefix_ordinal_26_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 25 ]]
verify_prefix_pre 24
stage=app_prefix_ordinal_26_file
mark_prefix 26 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260308223830_.sql >/dev/null 2>&1
mark_prefix 26 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_26_post
verify_prefix_checkpoint 26
mark_prefix 26 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=26
stage=app_prefix_ordinal_27_omitted
[[ $app_prefix_last_verified = 26 ]]
mark_prefix 27 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=27
stage=app_prefix_ordinal_28_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 27 ]]
verify_prefix_pre 26
stage=app_prefix_ordinal_28_file
mark_prefix 28 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260309071102_.sql >/dev/null 2>&1
mark_prefix 28 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_28_post
verify_prefix_checkpoint 28
mark_prefix 28 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=28
stage=app_prefix_ordinal_29_omitted
[[ $app_prefix_last_verified = 28 ]]
mark_prefix 29 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=29
stage=app_prefix_ordinal_30_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 29 ]]
verify_prefix_pre 28
stage=app_prefix_ordinal_30_file
mark_prefix 30 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260309073644_.sql >/dev/null 2>&1
mark_prefix 30 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_30_post
verify_prefix_checkpoint 30
mark_prefix 30 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=30
stage=app_prefix_ordinal_31_omitted
[[ $app_prefix_last_verified = 30 ]]
mark_prefix 31 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=31
stage=app_prefix_ordinal_32_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 31 ]]
verify_prefix_pre 30
stage=app_prefix_ordinal_32_file
mark_prefix 32 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260310062955_.sql >/dev/null 2>&1
mark_prefix 32 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_32_post
verify_prefix_checkpoint 32
mark_prefix 32 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=32
stage=app_prefix_ordinal_33_omitted
[[ $app_prefix_last_verified = 32 ]]
mark_prefix 33 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=33
stage=app_prefix_ordinal_34_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 33 ]]
verify_prefix_pre 32
stage=app_prefix_ordinal_34_file
mark_prefix 34 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260310063017_.sql >/dev/null 2>&1
mark_prefix 34 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_34_post
verify_prefix_checkpoint 34
mark_prefix 34 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=34
stage=app_prefix_ordinal_35_omitted
[[ $app_prefix_last_verified = 34 ]]
mark_prefix 35 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=35
stage=app_prefix_ordinal_36_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 35 ]]
verify_prefix_pre 34
stage=app_prefix_ordinal_36_sterile_precondition
verify_prefix_checkpoint 34
stage=app_prefix_ordinal_36_file
mark_prefix 36 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260317065356_.sql >/dev/null 2>&1
mark_prefix 36 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_36_post
verify_prefix_checkpoint 36
mark_prefix 36 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=36
stage=app_prefix_ordinal_37_omitted
[[ $app_prefix_last_verified = 36 ]]
[[ ${app_prefix_states:35:1} = V ]]
mark_prefix 37 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=37
stage=app_prefix_ordinal_38_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 37 ]]
verify_prefix_pre 36
stage=app_prefix_ordinal_38_file
mark_prefix 38 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260317230020_.sql >/dev/null 2>&1
mark_prefix 38 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_38_post
verify_prefix_checkpoint 38
mark_prefix 38 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=38
stage=app_prefix_ordinal_39_omitted
[[ $app_prefix_last_verified = 38 ]]
[[ ${app_prefix_states:37:1} = V ]]
mark_prefix 39 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=39
stage=app_prefix_ordinal_40_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 39 ]]
verify_prefix_pre 38
stage=app_prefix_ordinal_40_file
mark_prefix 40 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260324055504_.sql >/dev/null 2>&1
mark_prefix 40 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_40_post
verify_prefix_checkpoint 40
mark_prefix 40 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=40
stage=app_prefix_ordinal_41_omitted
[[ $app_prefix_last_verified = 40 ]]
[[ ${app_prefix_states:39:1} = V ]]
mark_prefix 41 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=41
stage=app_prefix_ordinal_42_omitted
[[ $app_prefix_last_verified = 41 ]]
verify_prefix_pre 40
mark_prefix 42 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=42
stage=app_prefix_ordinal_43_omitted
[[ $app_prefix_last_verified = 42 ]]
[[ ${app_prefix_states:41:1} = O ]]
mark_prefix 43 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=43
stage=app_prefix_ordinal_44_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 43 ]]
verify_prefix_pre 40
stage=app_prefix_ordinal_44_file
mark_prefix 44 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260324062307_.sql >/dev/null 2>&1
mark_prefix 44 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_44_post
verify_prefix_checkpoint 44
mark_prefix 44 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=44
stage=app_prefix_ordinal_45_omitted
[[ $app_prefix_last_verified = 44 ]]
[[ ${app_prefix_states:43:1} = V ]]
mark_prefix 45 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=45
stage=app_prefix_ordinal_46_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 45 ]]
verify_prefix_pre 44
stage=app_prefix_ordinal_46_pgcrypto_precondition
v=$(app_psql -At -c "select exists(select 1 from pg_extension e join pg_namespace n on n.oid=e.extnamespace join pg_proc p on p.pronamespace=n.oid join pg_depend d on d.classid='pg_proc'::regclass and d.objid=p.oid and d.refclassid='pg_extension'::regclass and d.refobjid=e.oid and d.deptype='e' where e.extname='pgcrypto' and n.nspname='extensions' and p.oid=to_regprocedure('gen_random_bytes(integer)') and pg_function_is_visible(p.oid) and has_function_privilege(current_user,p.oid,'EXECUTE')) and to_regclass('public.waitlist') is null")
[[ $v = t ]]
stage=app_prefix_ordinal_46_file
mark_prefix 46 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260326185513_.sql >/dev/null 2>&1
mark_prefix 46 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_46_post
verify_prefix_checkpoint 46
mark_prefix 46 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=46
stage=app_prefix_ordinal_47_omitted
[[ $app_prefix_last_verified = 46 ]]
[[ ${app_prefix_states:45:1} = V ]]
mark_prefix 47 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=47
stage=app_prefix_ordinal_48_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 47 ]]
verify_prefix_pre 46
stage=app_prefix_ordinal_48_file
mark_prefix 48 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260330064518_.sql >/dev/null 2>&1
mark_prefix 48 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_48_post
verify_prefix_checkpoint 48
mark_prefix 48 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=48
stage=app_prefix_ordinal_49_omitted
[[ $app_prefix_last_verified = 48 ]]
[[ ${app_prefix_states:47:1} = V ]]
mark_prefix 49 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=49
stage=app_prefix_ordinal_50_omitted
[[ $app_prefix_last_verified = 49 ]]
verify_prefix_pre 48
mark_prefix 50 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=50
stage=app_prefix_ordinal_51_omitted
[[ $app_prefix_last_verified = 50 ]]
[[ ${app_prefix_states:49:1} = O ]]
mark_prefix 51 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=51
stage=app_prefix_ordinal_52_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 51 ]]
verify_prefix_pre 48
stage=app_prefix_ordinal_52_sterile_precondition
verify_prefix_checkpoint 48
stage=app_prefix_ordinal_52_original_fk_precondition
v=$(dbread "select count(*)=10 from pg_constraint c join pg_class t on t.oid=c.conrelid join pg_namespace n on n.oid=t.relnamespace where n.nspname='public' and c.contype='f' and c.convalidated and c.conname in ('conversations_match_id_fkey', 'favorites_item_id_fkey', 'item_images_item_id_fkey', 'item_videos_item_id_fkey', 'matches_item_a_id_fkey', 'matches_item_b_id_fkey', 'messages_conversation_id_fkey', 'ratings_match_id_fkey', 'swipes_item_id_fkey', 'video_likes_video_id_fkey')")
[[ $v = t ]]
stage=app_prefix_ordinal_52_file
mark_prefix 52 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260331154111_.sql >/dev/null 2>&1
mark_prefix 52 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_52_post
verify_prefix_checkpoint 52
mark_prefix 52 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=52
stage=app_prefix_ordinal_53_omitted
[[ $app_prefix_last_verified = 52 ]]
[[ ${app_prefix_states:51:1} = V ]]
mark_prefix 53 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=53
stage=app_prefix_ordinal_54_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 53 ]]
verify_prefix_pre 52
stage=app_prefix_ordinal_54_metadata_precondition
verify_prefix_checkpoint 52
stage=app_prefix_ordinal_54_file
mark_prefix 54 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260407175202_.sql >/dev/null 2>&1
mark_prefix 54 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_54_post
verify_prefix_checkpoint 54
mark_prefix 54 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=54
stage=app_prefix_ordinal_55_omitted
[[ $app_prefix_last_verified = 54 ]]
[[ ${app_prefix_states:53:1} = V ]]
mark_prefix 55 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=55
stage=app_prefix_ordinal_56_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 55 ]]
verify_prefix_pre 54
stage=app_prefix_ordinal_56_metadata_precondition
verify_prefix_checkpoint 54
stage=app_prefix_ordinal_56_file
mark_prefix 56 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260407180636_.sql >/dev/null 2>&1
mark_prefix 56 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_56_post
verify_prefix_checkpoint 56
mark_prefix 56 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=56
stage=app_prefix_ordinal_57_omitted
[[ $app_prefix_last_verified = 56 ]]
[[ ${app_prefix_states:55:1} = V ]]
mark_prefix 57 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=57
stage=app_prefix_ordinal_58_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 57 ]]
verify_prefix_pre 56
stage=app_prefix_ordinal_58_metadata_precondition
verify_prefix_checkpoint 56
stage=app_prefix_ordinal_58_file
mark_prefix 58 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260409231720_.sql >/dev/null 2>&1
mark_prefix 58 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_58_post
verify_prefix_checkpoint 58
mark_prefix 58 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=58
stage=app_prefix_ordinal_59_omitted
[[ $app_prefix_last_verified = 58 ]]
[[ ${app_prefix_states:57:1} = V ]]
mark_prefix 59 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=59
stage=app_prefix_ordinal_60_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 59 ]]
verify_prefix_pre 58
stage=app_prefix_ordinal_60_metadata_precondition
verify_prefix_checkpoint 58
stage=app_prefix_ordinal_60_anchor_admission
python3 -I -B .github/hypou-disposable-backend/anchor_proof.py . .github/hypou-disposable-backend/j47-expected-metadata.json >/dev/null 2>&1
app_derivative_source_sha=ef599995181ed4deff1c0d44da1f7243ad73c38706efe203791da943dbbc44bd
app_derivative_candidate_sha=3063a505381d381e5c972818ed4b38d12c91a015fe73e66ed54242b1b2e3b028
stage=app_prefix_ordinal_60_derivative
mark_prefix 60 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_derivative_attempted=true
# pipefail is enabled at entry; both producer and single-transaction consumer must succeed.
python3 -I -B .github/hypou-disposable-backend/j47-anchor-stream.py 2>/dev/null | app_psql --single-transaction -f - >/dev/null 2>&1
mark_prefix 60 C
app_prefix_committed=$((app_prefix_committed+1))
app_derivative_committed=true
stage=app_prefix_ordinal_60_post
verify_prefix_checkpoint 60
mark_prefix 60 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_derivative_verified=true
app_prefix_last_verified=60
stage=app_prefix_ordinal_61_omitted
[[ $app_prefix_last_verified = 60 ]]
[[ ${app_prefix_states:59:1} = V ]]
[[ $app_derivative_committed = true && $app_derivative_verified = true ]]
mark_prefix 61 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=61
stage=app_prefix_ordinal_62_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 61 ]]
verify_prefix_pre 60
stage=app_prefix_ordinal_62_metadata_precondition
verify_prefix_checkpoint 60
stage=app_prefix_ordinal_62_file
mark_prefix 62 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260414204005_.sql >/dev/null 2>&1
mark_prefix 62 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_62_post
verify_prefix_checkpoint 62
mark_prefix 62 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=62
stage=app_prefix_ordinal_63_omitted
[[ $app_prefix_last_verified = 62 ]]
[[ ${app_prefix_states:61:1} = V ]]
mark_prefix 63 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=63
stage=app_prefix_ordinal_64_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 63 ]]
verify_prefix_pre 62
stage=app_prefix_ordinal_64_metadata_precondition
verify_prefix_checkpoint 62
stage=app_prefix_ordinal_64_file
mark_prefix 64 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260416071608_.sql >/dev/null 2>&1
mark_prefix 64 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_64_post
verify_prefix_checkpoint 64
mark_prefix 64 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=64
stage=app_prefix_ordinal_65_omitted
[[ $app_prefix_last_verified = 64 ]]
[[ ${app_prefix_states:63:1} = V ]]
mark_prefix 65 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=65
stage=app_prefix_ordinal_66_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 65 ]]
verify_prefix_pre 64
stage=app_prefix_ordinal_66_metadata_precondition
verify_prefix_checkpoint 64
stage=app_prefix_ordinal_66_file
mark_prefix 66 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260421185635_.sql >/dev/null 2>&1
mark_prefix 66 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_66_post
verify_prefix_checkpoint 66
mark_prefix 66 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=66
stage=app_prefix_ordinal_67_omitted
[[ $app_prefix_last_verified = 66 ]]
[[ ${app_prefix_states:65:1} = V ]]
mark_prefix 67 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=67
stage=app_prefix_ordinal_68_omitted
[[ $app_prefix_last_verified = 67 ]]
verify_prefix_pre 66
mark_prefix 68 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=68
stage=app_prefix_ordinal_69_omitted
[[ $app_prefix_last_verified = 68 ]]
[[ ${app_prefix_states:67:1} = O ]]
mark_prefix 69 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=69
stage=app_prefix_ordinal_70_omitted
[[ $app_prefix_last_verified = 69 ]]
verify_prefix_pre 66
mark_prefix 70 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=70
stage=app_prefix_ordinal_71_omitted
[[ $app_prefix_last_verified = 70 ]]
[[ ${app_prefix_states:69:1} = O ]]
mark_prefix 71 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=71
stage=app_prefix_ordinal_72_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 71 ]]
verify_prefix_pre 66
stage=app_prefix_ordinal_72_metadata_precondition
verify_prefix_checkpoint 66
stage=app_prefix_ordinal_72_file
mark_prefix 72 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260506003229_.sql >/dev/null 2>&1
mark_prefix 72 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_72_post
verify_prefix_checkpoint 72
mark_prefix 72 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=72
stage=app_prefix_ordinal_73_omitted
[[ $app_prefix_last_verified = 72 ]]
[[ ${app_prefix_states:71:1} = V ]]
mark_prefix 73 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=73
stage=app_prefix_ordinal_74_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 73 ]]
verify_prefix_pre 72
stage=app_prefix_ordinal_74_metadata_precondition
verify_prefix_checkpoint 72
stage=app_prefix_ordinal_74_empty_unique_precondition
v=$(dbread "select (select count(*) from public.item_videos)=0 and to_regclass('public.item_videos_item_id_unique') is null and not exists(select 1 from pg_constraint where conrelid='public.item_videos'::regclass and conname='item_videos_item_id_unique')")
[[ $v = t ]]
stage=app_prefix_ordinal_74_file
mark_prefix 74 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260506004612_.sql >/dev/null 2>&1
mark_prefix 74 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_74_post
verify_prefix_checkpoint 74
mark_prefix 74 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=74
stage=app_prefix_ordinal_75_omitted
[[ $app_prefix_last_verified = 74 ]]
[[ ${app_prefix_states:73:1} = V ]]
mark_prefix 75 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=75
stage=app_prefix_ordinal_76_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 75 ]]
verify_prefix_pre 74
stage=app_prefix_ordinal_76_metadata_precondition
verify_prefix_checkpoint 74
stage=app_prefix_ordinal_76_empty_backfill_precondition
v=$(dbread "select to_regclass('public.match_items') is null and (select count(*) from public.matches)=0 and (select count(*) from public.items)=0 and (select count(*) from auth.users)=0")
[[ $v = t ]]
stage=app_prefix_ordinal_76_file
mark_prefix 76 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260506010818_.sql >/dev/null 2>&1
mark_prefix 76 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_76_post
verify_prefix_checkpoint 76
mark_prefix 76 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=76
stage=app_prefix_ordinal_77_omitted
[[ $app_prefix_last_verified = 76 ]]
[[ ${app_prefix_states:75:1} = V ]]
mark_prefix 77 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=77
stage=app_prefix_ordinal_78_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 77 ]]
verify_prefix_pre 76
stage=app_prefix_ordinal_78_metadata_precondition
verify_prefix_checkpoint 76
stage=app_prefix_ordinal_78_file
mark_prefix 78 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260508070533_.sql >/dev/null 2>&1
mark_prefix 78 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_78_post
verify_prefix_checkpoint 78
mark_prefix 78 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=78
stage=app_prefix_ordinal_79_omitted
[[ $app_prefix_last_verified = 78 ]]
[[ ${app_prefix_states:77:1} = V ]]
mark_prefix 79 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=79
stage=app_prefix_ordinal_80_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 79 ]]
verify_prefix_pre 78
stage=app_prefix_ordinal_80_metadata_precondition
verify_prefix_checkpoint 78
stage=app_prefix_ordinal_80_file
mark_prefix 80 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260510231659_.sql >/dev/null 2>&1
mark_prefix 80 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_80_post
verify_prefix_checkpoint 80
mark_prefix 80 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=80
stage=app_prefix_ordinal_81_omitted
[[ $app_prefix_last_verified = 80 ]]
[[ ${app_prefix_states:79:1} = V ]]
mark_prefix 81 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=81
stage=app_prefix_ordinal_82_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 81 ]]
verify_prefix_pre 80
stage=app_prefix_ordinal_82_metadata_precondition
verify_prefix_checkpoint 80
stage=app_prefix_ordinal_82_file
mark_prefix 82 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260511204318_.sql >/dev/null 2>&1
mark_prefix 82 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_82_post
verify_prefix_checkpoint 82
mark_prefix 82 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=82
stage=app_prefix_ordinal_83_omitted
[[ $app_prefix_last_verified = 82 ]]
[[ ${app_prefix_states:81:1} = V ]]
mark_prefix 83 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=83
stage=app_prefix_ordinal_84_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 83 ]]
verify_prefix_pre 82
stage=app_prefix_ordinal_84_metadata_precondition
verify_prefix_checkpoint 82
stage=app_prefix_ordinal_84_file
mark_prefix 84 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260512081521_.sql >/dev/null 2>&1
mark_prefix 84 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_84_post
verify_prefix_checkpoint 84
mark_prefix 84 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=84
stage=app_prefix_ordinal_85_omitted
[[ $app_prefix_last_verified = 84 ]]
[[ ${app_prefix_states:83:1} = V ]]
mark_prefix 85 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=85
stage=app_prefix_ordinal_86_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 85 ]]
verify_prefix_pre 84
stage=app_prefix_ordinal_86_metadata_precondition
verify_prefix_checkpoint 84
stage=app_prefix_ordinal_86_file
mark_prefix 86 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260512081703_.sql >/dev/null 2>&1
mark_prefix 86 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_86_post
verify_prefix_checkpoint 86
mark_prefix 86 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=86
stage=app_prefix_ordinal_87_omitted
[[ $app_prefix_last_verified = 86 ]]
[[ ${app_prefix_states:85:1} = V ]]
mark_prefix 87 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=87
stage=app_prefix_ordinal_88_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 87 ]]
verify_prefix_pre 86
stage=app_prefix_ordinal_88_metadata_precondition
verify_prefix_checkpoint 86
stage=app_prefix_ordinal_88_file
mark_prefix 88 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260514090956_.sql >/dev/null 2>&1
mark_prefix 88 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_88_post
verify_prefix_checkpoint 88
mark_prefix 88 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=88
stage=app_prefix_ordinal_89_omitted
[[ $app_prefix_last_verified = 88 ]]
[[ ${app_prefix_states:87:1} = V ]]
mark_prefix 89 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=89
stage=app_prefix_ordinal_90_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 89 ]]
verify_prefix_pre 88
stage=app_prefix_ordinal_90_metadata_precondition
verify_prefix_checkpoint 88
stage=app_prefix_ordinal_90_anchor_admission
python3 -I -B .github/hypou-disposable-backend/j49-anchor-stream.py proof 90 >/dev/null 2>&1
app_d90_source_sha=41b31f4e0d3e744ac36cec10a1d58568e8ad20a1ca0d4d40386e0cf9abe3a39c
app_d90_candidate_sha=fae28f356a14f816797a46724d584458a20f0870925ec08822d87ebfa3cb92f0
stage=app_prefix_ordinal_90_derivative
mark_prefix 90 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_d90_attempted=true
python3 -I -B .github/hypou-disposable-backend/j49-anchor-stream.py stream 90 2>/dev/null | app_psql --single-transaction -f - >/dev/null 2>&1
mark_prefix 90 C
app_prefix_committed=$((app_prefix_committed+1))
app_d90_committed=true
stage=app_prefix_ordinal_90_post
verify_prefix_checkpoint 90
mark_prefix 90 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_d90_verified=true
app_prefix_last_verified=90
stage=app_prefix_ordinal_91_omitted
[[ $app_prefix_last_verified = 90 ]]
[[ ${app_prefix_states:89:1} = V ]]
[[ $app_d90_committed = true && $app_d90_verified = true ]]
mark_prefix 91 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=91
stage=app_prefix_ordinal_92_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 91 ]]
verify_prefix_pre 90
stage=app_prefix_ordinal_92_metadata_precondition
verify_prefix_checkpoint 90
stage=app_prefix_ordinal_92_anchor_admission
python3 -I -B .github/hypou-disposable-backend/j49-anchor-stream.py proof 92 >/dev/null 2>&1
app_d92_source_sha=6a8b029c69f85cc13bf9f2a6ea33448b7fe8f07dae1999a689c4a4a9aa5f744f
app_d92_candidate_sha=ff9607622b0d5ed3841e551de2f9c7030b11cb510ad295ac7e15535a737478ce
stage=app_prefix_ordinal_92_derivative
mark_prefix 92 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_d92_attempted=true
python3 -I -B .github/hypou-disposable-backend/j49-anchor-stream.py stream 92 2>/dev/null | app_psql --single-transaction -f - >/dev/null 2>&1
mark_prefix 92 C
app_prefix_committed=$((app_prefix_committed+1))
app_d92_committed=true
stage=app_prefix_ordinal_92_post
verify_prefix_checkpoint 92
mark_prefix 92 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_d92_verified=true
app_prefix_last_verified=92
stage=app_prefix_ordinal_93_omitted
[[ $app_prefix_last_verified = 92 ]]
[[ ${app_prefix_states:91:1} = V ]]
[[ $app_d92_committed = true && $app_d92_verified = true ]]
mark_prefix 93 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=93
stage=app_prefix_ordinal_94_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 93 ]]
verify_prefix_pre 92
stage=app_prefix_ordinal_94_metadata_precondition
verify_prefix_checkpoint 92
stage=app_prefix_ordinal_94_file
mark_prefix 94 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260520003611_.sql >/dev/null 2>&1
mark_prefix 94 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_94_post
verify_prefix_checkpoint 94
mark_prefix 94 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=94
stage=app_prefix_ordinal_95_omitted
[[ $app_prefix_last_verified = 94 ]]
[[ ${app_prefix_states:93:1} = V ]]
mark_prefix 95 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=95
stage=app_prefix_ordinal_96_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 95 ]]
verify_prefix_pre 94
stage=app_prefix_ordinal_96_metadata_precondition
verify_prefix_checkpoint 94
stage=app_prefix_ordinal_96_file
mark_prefix 96 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260520004125_.sql >/dev/null 2>&1
mark_prefix 96 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_96_post
verify_prefix_checkpoint 96
mark_prefix 96 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=96
stage=app_prefix_ordinal_97_omitted
[[ $app_prefix_last_verified = 96 ]]
[[ ${app_prefix_states:95:1} = V ]]
mark_prefix 97 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=97
stage=app_prefix_ordinal_98_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 97 ]]
verify_prefix_pre 96
stage=app_prefix_ordinal_98_metadata_precondition
verify_prefix_checkpoint 96
stage=app_prefix_ordinal_98_file
mark_prefix 98 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260526202748_.sql >/dev/null 2>&1
mark_prefix 98 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_98_post
verify_prefix_checkpoint 98
mark_prefix 98 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=98
stage=app_prefix_ordinal_99_omitted
[[ $app_prefix_last_verified = 98 ]]
[[ ${app_prefix_states:97:1} = V ]]
mark_prefix 99 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=99
stage=app_prefix_ordinal_100_omitted
[[ $app_prefix_last_verified = 99 ]]
verify_prefix_pre 98
mark_prefix 100 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=100
stage=app_prefix_ordinal_101_omitted
[[ $app_prefix_last_verified = 100 ]]
[[ ${app_prefix_states:99:1} = O ]]
mark_prefix 101 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=101
stage=app_prefix_ordinal_102_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 101 ]]
verify_prefix_pre 98
stage=app_prefix_ordinal_102_metadata_precondition
verify_prefix_checkpoint 98
# Fixed read-only scalar assertions in the SAME transaction before and after
# the unmodified source bytes. False or NULL takes the explicit CASE false branch
# yields divide-by-zero under ON_ERROR_STOP and rolls the whole file back.
app_102_pre_sql="select 'HYPOU_J50C_PRE_OK' where 1 / (case when (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0 and (select count(*) from auth.audit_log_entries)=0 and (select count(*) from auth.flow_state)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.instances)=0 and (select count(*) from auth.mfa_amr_claims)=0 and (select count(*) from auth.mfa_challenges)=0 and (select count(*) from auth.mfa_factors)=0 and (select count(*) from auth.oauth_clients)=0 and (select count(*) from auth.one_time_tokens)=0 and (select count(*) from auth.refresh_tokens)=0 and (select count(*) from auth.saml_providers)=0 and (select count(*) from auth.saml_relay_states)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.sso_domains)=0 and (select count(*) from auth.sso_providers)=0 and (select count(*) from auth.users)=0 and (select count(*) from storage.buckets_analytics)=0 and (select count(*) from storage.objects)=0 and to_regclass('storage.prefixes') is null and (select count(*) from storage.s3_multipart_uploads)=0 and (select count(*) from storage.s3_multipart_uploads_parts)=0 and (select count(*) from storage.buckets)=4 and current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['public','extensions']::name[] and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where pid<>pg_backend_pid() and (backend_type='client backend' or client_addr is not null or backend_type ~* 'pg_net|pg_cron|logical replication worker')) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null) and not exists(select 1 from pg_extension where extname='pg_net') and to_regclass('net.http_request_queue') is null and to_regclass('net._http_response') is null and not exists(select 1 from pg_constraint where contype='f' and confrelid='public.reports'::regclass) and (select count(*) from pg_constraint where conname='conversations_match_id_key')=1 and (select count(*) from pg_constraint where conname='conversations_match_id_key' and conrelid='public.conversations'::regclass)=1 and to_regclass('public.ai_validation_throttle') is null and to_regclass('public.reports_unique_pending') is null and not exists(select 1 from pg_constraint where conrelid='public.matches'::regclass and conname='matches_status_check') and not exists(select 1 from pg_constraint where conname='ratings_unique_per_rater_match') then 1 else 0 end)=1"
app_102_post_sql="select 'HYPOU_J50C_POST_OK' where 1 / (case when (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0 and (select count(*) from auth.audit_log_entries)=0 and (select count(*) from auth.flow_state)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.instances)=0 and (select count(*) from auth.mfa_amr_claims)=0 and (select count(*) from auth.mfa_challenges)=0 and (select count(*) from auth.mfa_factors)=0 and (select count(*) from auth.oauth_clients)=0 and (select count(*) from auth.one_time_tokens)=0 and (select count(*) from auth.refresh_tokens)=0 and (select count(*) from auth.saml_providers)=0 and (select count(*) from auth.saml_relay_states)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.sso_domains)=0 and (select count(*) from auth.sso_providers)=0 and (select count(*) from auth.users)=0 and (select count(*) from storage.buckets_analytics)=0 and (select count(*) from storage.objects)=0 and to_regclass('storage.prefixes') is null and (select count(*) from storage.s3_multipart_uploads)=0 and (select count(*) from storage.s3_multipart_uploads_parts)=0 and (select count(*) from storage.buckets)=4 and current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['public','extensions']::name[] and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where pid<>pg_backend_pid() and (backend_type='client backend' or client_addr is not null or backend_type ~* 'pg_net|pg_cron|logical replication worker')) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null) and not exists(select 1 from pg_extension where extname='pg_net') and to_regclass('net.http_request_queue') is null and to_regclass('net._http_response') is null and not exists(select 1 from pg_constraint where contype='f' and confrelid='public.reports'::regclass) and (select count(*) from pg_constraint where conname='conversations_match_id_key')=1 and (select count(*) from pg_constraint where conname='conversations_match_id_key' and conrelid='public.conversations'::regclass)=1 and (select count(*) from pg_constraint where conname='ratings_unique_per_rater_match')=1 and (select count(*) from pg_constraint where conname='ratings_unique_per_rater_match' and conrelid='public.ratings'::regclass)=1 and (select count(*) from pg_constraint where conrelid='public.matches'::regclass and conname='matches_status_check')=1 and to_regclass('public.reports_unique_pending') is not null then 1 else 0 end)=1"
stage=app_prefix_ordinal_102_empty_same_transaction
mark_prefix 102 A
app_prefix_attempted=$((app_prefix_attempted+1))
# The only source payload is the exact reviewed input file. Suppress stderr;
# stdout goes only to bounded fixed-enum marker parser, never logs or receipt.
# pipefail requires both psql and parser exit zero before C can be marked.
if marker_observation=$(app_psql --single-transaction -qAt -c "$app_102_pre_sql" -f - -c "select 'HYPOU_J50C_SOURCE_OK'" -c "$app_102_post_sql" < supabase/migrations/20260601175715_.sql 2>/dev/null | python3 -I -B .github/hypou-disposable-backend/j50c-marker-parser.py 2>/dev/null); then
  app_102_pipeline_ok=true
else
  app_102_pipeline_ok=false
fi
case "$marker_observation" in pre_not_confirmed|pre_confirmed|source_confirmed|post_confirmed|invalid_markers) app_102_marker_state="$marker_observation";; *) app_102_marker_state=invalid_markers;; esac
unset marker_observation
case "$app_102_marker_state:$app_102_pipeline_ok" in
  post_confirmed:true) app_102_commit_outcome=committed;;
  post_confirmed:false) app_102_commit_outcome=commit_or_transport_unconfirmed;;
  source_confirmed:*) app_102_commit_outcome=post_unconfirmed;;
  pre_confirmed:*) app_102_commit_outcome=source_unconfirmed;;
  pre_not_confirmed:*) app_102_commit_outcome=pre_unconfirmed;;
  *) app_102_commit_outcome=invalid_markers;;
esac
stage=app_prefix_ordinal_102_marker_outcome
[[ $app_102_marker_state = post_confirmed && $app_102_pipeline_ok = true && $app_102_commit_outcome = committed ]]
mark_prefix 102 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_102_post
verify_prefix_checkpoint 102
mark_prefix 102 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=102
stage=app_prefix_ordinal_103_omitted
[[ $app_prefix_last_verified = 102 ]]
[[ ${app_prefix_states:101:1} = V ]]
mark_prefix 103 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=103
stage=app_prefix_ordinal_104_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 103 ]]
verify_prefix_pre 102
stage=app_prefix_ordinal_104_metadata_precondition
verify_prefix_checkpoint 102
stage=app_prefix_ordinal_104_file
mark_prefix 104 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260602182725_.sql >/dev/null 2>&1
mark_prefix 104 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_104_post
verify_prefix_checkpoint 104
mark_prefix 104 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=104
stage=app_prefix_ordinal_105_omitted
[[ $app_prefix_last_verified = 104 ]]
[[ ${app_prefix_states:103:1} = V ]]
mark_prefix 105 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=105
stage=app_prefix_ordinal_106_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 105 ]]
verify_prefix_pre 104
stage=app_prefix_ordinal_106_metadata_precondition
verify_prefix_checkpoint 104
stage=app_prefix_ordinal_106_file
mark_prefix 106 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260602193958_.sql >/dev/null 2>&1
mark_prefix 106 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_106_post
verify_prefix_checkpoint 106
mark_prefix 106 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=106
stage=app_prefix_ordinal_107_omitted
[[ $app_prefix_last_verified = 106 ]]
[[ ${app_prefix_states:105:1} = V ]]
mark_prefix 107 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_prefix_last_verified=107
stage=app_prefix_ordinal_108_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 107 ]]
verify_prefix_pre 106
stage=app_prefix_ordinal_108_metadata_precondition
verify_prefix_checkpoint 106
stage=app_prefix_ordinal_108_exact_drop_precondition
v=$(dbread "select to_regprocedure('public.get_my_matches()') is not null and not exists(select 1 from pg_depend d where d.refclassid='pg_proc'::regclass and d.refobjid=to_regprocedure('public.get_my_matches()'))")
[[ $v = t ]]
stage=app_prefix_ordinal_108_file
mark_prefix 108 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260616183000_add_cash_completion_to_proposals.sql >/dev/null 2>&1
mark_prefix 108 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_108_post
verify_prefix_checkpoint 108
mark_prefix 108 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=108
stage=app_prefix_ordinal_109_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 108 ]]
verify_prefix_pre 108
stage=app_prefix_ordinal_109_metadata_precondition
verify_prefix_checkpoint 108
# Local source NOTIFY is conditional on actual absent listener/API and worker
# state. LISTEN registrations are session-local; require *no other client
# backend* and no listening channel in this local session. Verify using admin
# read-only observation and again within the SAME migration transaction.
verify_notify109_no_listener(){
  local v
  verify_app_sterile_pair || return 1
  verify_app_workers_off || return 1
  verify_app_no_pgnet || return 1
  verify_app_no_pgcron || return 1
  [[ $rest_removed = true && $rest_holder_removed = true && $storage_runtime_removed = true && $auth_runtime_removed = true && -z $aid && -z $hid && -z $rid && -z $sid ]] || return 1
  stage=app_prefix_ordinal_109_no_listener_observation
  v=$(dbread "select not exists(select 1 from pg_stat_activity where pid<>pg_backend_pid() and (backend_type='client backend' or client_addr is not null or backend_type ~* 'pg_net|pg_cron|logical replication worker')) and not exists(select 1 from pg_listening_channels()) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null)") || return 1
  [[ $v = t ]]
}
stage=app_prefix_ordinal_109_no_listener_precondition
verify_notify109_no_listener
app_notify109_pre_verified=true
# Fixed, read-only before/after assertion in the source transaction.
app_109_no_listener_sql="select 1 / (case when current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['public','extensions']::name[] and not exists(select 1 from pg_stat_activity where pid<>pg_backend_pid() and (backend_type='client backend' or client_addr is not null or backend_type ~* 'pg_net|pg_cron|logical replication worker')) and not exists(select 1 from pg_listening_channels()) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null) and not exists(select 1 from pg_extension where extname='pg_net') and to_regclass('net.http_request_queue') is null and to_regclass('net._http_response') is null then 1 else 0 end)"
stage=app_prefix_ordinal_109_no_listener_same_transaction
mark_prefix 109 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -c "$app_109_no_listener_sql" -f - -c "$app_109_no_listener_sql" < supabase/migrations/20260621190000_add_item_image_focal_point.sql >/dev/null 2>&1
mark_prefix 109 C
app_prefix_committed=$((app_prefix_committed+1))
app_notify109_committed=true
stage=app_prefix_ordinal_109_post
verify_prefix_checkpoint 109
verify_notify109_no_listener
app_notify109_post_verified=true
mark_prefix 109 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=109
stage=app_prefix_ordinal_110_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 109 ]]
verify_prefix_pre 109
stage=app_prefix_ordinal_110_metadata_precondition
verify_prefix_checkpoint 109
stage=app_prefix_ordinal_110_file
mark_prefix 110 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260625090000_add_conversation_archives.sql >/dev/null 2>&1
mark_prefix 110 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_110_post
verify_prefix_checkpoint 110
mark_prefix 110 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=110
stage=app_prefix_ordinal_111_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 110 ]]
verify_prefix_pre 110
stage=app_prefix_ordinal_111_metadata_precondition
verify_prefix_checkpoint 110
stage=app_prefix_ordinal_111_file
mark_prefix 111 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260629120000_soft_delete_messages_items.sql >/dev/null 2>&1
mark_prefix 111 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_111_post
verify_prefix_checkpoint 111
mark_prefix 111 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=111
stage=app_prefix_ordinal_112_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 111 ]]
verify_prefix_pre 111
stage=app_prefix_ordinal_112_metadata_precondition
verify_prefix_checkpoint 111
stage=app_prefix_ordinal_112_anchor_admission
python3 -I -B .github/hypou-disposable-backend/j52-anchor-stream.py proof 112 >/dev/null 2>&1
app_d112_source_sha=db0c4c5dbfd5544fba1953f412449a162522073541475788c51f8cc5175ed342
app_d112_candidate_sha=dfacb378605564f9277d1475c7e91c27c39424a1ddf43b0c023d804407beae3e
stage=app_prefix_ordinal_112_derivative
mark_prefix 112 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_d112_attempted=true
python3 -I -B .github/hypou-disposable-backend/j52-anchor-stream.py stream 112 2>/dev/null | app_psql --single-transaction -f - >/dev/null 2>&1
mark_prefix 112 C
app_prefix_committed=$((app_prefix_committed+1))
app_d112_committed=true
stage=app_prefix_ordinal_112_post
verify_prefix_checkpoint 112
mark_prefix 112 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_d112_verified=true
app_prefix_last_verified=112
stage=app_prefix_ordinal_113_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 112 ]]
verify_prefix_pre 112
stage=app_prefix_ordinal_113_metadata_precondition
verify_prefix_checkpoint 112
stage=app_prefix_ordinal_113_file
mark_prefix 113 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260713150000_trade_cancellation_contract.sql >/dev/null 2>&1
mark_prefix 113 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_113_post
verify_prefix_checkpoint 113
mark_prefix 113 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=113
stage=app_prefix_ordinal_114_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 113 ]]
verify_prefix_pre 113
stage=app_prefix_ordinal_114_metadata_precondition
verify_prefix_checkpoint 113
stage=app_prefix_ordinal_114_file
mark_prefix 114 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260713152000_call_missed_message.sql >/dev/null 2>&1
mark_prefix 114 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_114_post
verify_prefix_checkpoint 114
mark_prefix 114 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=114
stage=app_prefix_ordinal_115_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 114 ]]
verify_prefix_pre 114
stage=app_prefix_ordinal_115_metadata_precondition
verify_prefix_checkpoint 114
stage=app_prefix_ordinal_115_anchor_admission
python3 -I -B .github/hypou-disposable-backend/j53-anchor-stream.py proof 115 >/dev/null 2>&1
app_d115_source_sha=ff18ba1c8a6872801688ad2545a6afa79ac3b425d4e97271bbc398beba01d6cc
app_d115_candidate_sha=c967ba76e49f4246f3eb864a4a913a0cac39fc979bf5cfccbe1895e82959f473
stage=app_prefix_ordinal_115_derivative
mark_prefix 115 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_d115_attempted=true
python3 -I -B .github/hypou-disposable-backend/j53-anchor-stream.py stream 115 2>/dev/null | app_psql --single-transaction -f - >/dev/null 2>&1
mark_prefix 115 C
app_prefix_committed=$((app_prefix_committed+1))
app_d115_committed=true
stage=app_prefix_ordinal_115_post
verify_prefix_checkpoint 115
mark_prefix 115 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_d115_verified=true
app_prefix_last_verified=115
stage=app_prefix_ordinal_116_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 115 ]]
verify_prefix_pre 115
stage=app_prefix_ordinal_116_metadata_precondition
verify_prefix_checkpoint 115
stage=app_prefix_ordinal_116_file
mark_prefix 116 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260713200000_add_conversation_hype_state.sql >/dev/null 2>&1
mark_prefix 116 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_116_post
verify_prefix_checkpoint 116
mark_prefix 116 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=116
stage=app_prefix_ordinal_117_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 116 ]]
verify_prefix_pre 116
stage=app_prefix_ordinal_117_metadata_precondition
verify_prefix_checkpoint 116
stage=app_prefix_ordinal_117_file
mark_prefix 117 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260713210000_enforce_blocked_conversation_interactions.sql >/dev/null 2>&1
mark_prefix 117 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_117_post
verify_prefix_checkpoint 117
mark_prefix 117 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=117
stage=app_prefix_ordinal_118_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 117 ]]
verify_prefix_pre 117
stage=app_prefix_ordinal_118_metadata_precondition
verify_prefix_checkpoint 117
stage=app_prefix_ordinal_118_file
mark_prefix 118 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260714090000_trade_actions_and_blocked_calls.sql >/dev/null 2>&1
mark_prefix 118 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_118_post
verify_prefix_checkpoint 118
mark_prefix 118 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=118
stage=app_prefix_ordinal_119_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 118 ]]
verify_prefix_pre 118
stage=app_prefix_ordinal_119_metadata_precondition
verify_prefix_checkpoint 118
# Exact historical UPDATE source is admissible only on actual comprehensive
# zero-state both before and after, in the same single-file transaction.
# Prior known removed storage.prefixes remains an exact absence assertion.
app_119_pre_sql="select 'HYPOU_J54_PRE_OK' where 1 / (case when (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0 and (select count(*) from auth.audit_log_entries)=0 and (select count(*) from auth.flow_state)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.instances)=0 and (select count(*) from auth.mfa_amr_claims)=0 and (select count(*) from auth.mfa_challenges)=0 and (select count(*) from auth.mfa_factors)=0 and (select count(*) from auth.oauth_clients)=0 and (select count(*) from auth.one_time_tokens)=0 and (select count(*) from auth.refresh_tokens)=0 and (select count(*) from auth.saml_providers)=0 and (select count(*) from auth.saml_relay_states)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.sso_domains)=0 and (select count(*) from auth.sso_providers)=0 and (select count(*) from auth.users)=0 and (select count(*) from storage.buckets_analytics)=0 and (select count(*) from storage.objects)=0 and (select count(*) from storage.s3_multipart_uploads)=0 and (select count(*) from storage.s3_multipart_uploads_parts)=0 and to_regclass('storage.prefixes') is null and (select count(*) from storage.buckets)=4 and current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['public','extensions']::name[] and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where pid<>pg_backend_pid() and (backend_type='client backend' or client_addr is not null or backend_type ~* 'pg_net|pg_cron|logical replication worker')) and not exists(select 1 from pg_listening_channels()) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null) and not exists(select 1 from pg_extension where extname in ('pg_net','pg_cron')) and to_regclass('net.http_request_queue') is null and to_regclass('net._http_response') is null and to_regclass('cron.job') is null and to_regclass('cron.job_run_details') is null and not exists(select 1 from pg_constraint where contype='f' and confrelid='public.profiles'::regclass) and not exists(select 1 from pg_rewrite where ev_class='public.profiles'::regclass) and not exists(select 1 from pg_trigger where tgrelid='public.profiles'::regclass and not tgisinternal and (tgtype::integer & 1)=0) then 1 else 0 end)=1"
app_119_post_sql="select 'HYPOU_J54_POST_OK' where 1 / (case when (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0 and (select count(*) from auth.audit_log_entries)=0 and (select count(*) from auth.flow_state)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.instances)=0 and (select count(*) from auth.mfa_amr_claims)=0 and (select count(*) from auth.mfa_challenges)=0 and (select count(*) from auth.mfa_factors)=0 and (select count(*) from auth.oauth_clients)=0 and (select count(*) from auth.one_time_tokens)=0 and (select count(*) from auth.refresh_tokens)=0 and (select count(*) from auth.saml_providers)=0 and (select count(*) from auth.saml_relay_states)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.sso_domains)=0 and (select count(*) from auth.sso_providers)=0 and (select count(*) from auth.users)=0 and (select count(*) from storage.buckets_analytics)=0 and (select count(*) from storage.objects)=0 and (select count(*) from storage.s3_multipart_uploads)=0 and (select count(*) from storage.s3_multipart_uploads_parts)=0 and to_regclass('storage.prefixes') is null and (select count(*) from storage.buckets)=4 and current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['public','extensions']::name[] and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where pid<>pg_backend_pid() and (backend_type='client backend' or client_addr is not null or backend_type ~* 'pg_net|pg_cron|logical replication worker')) and not exists(select 1 from pg_listening_channels()) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null) and not exists(select 1 from pg_extension where extname in ('pg_net','pg_cron')) and to_regclass('net.http_request_queue') is null and to_regclass('net._http_response') is null and to_regclass('cron.job') is null and to_regclass('cron.job_run_details') is null and not exists(select 1 from pg_constraint where contype='f' and confrelid='public.profiles'::regclass) and not exists(select 1 from pg_rewrite where ev_class='public.profiles'::regclass) and not exists(select 1 from pg_trigger where tgrelid='public.profiles'::regclass and not tgisinternal and (tgtype::integer & 1)=0) then 1 else 0 end)=1"
stage=app_prefix_ordinal_119_empty_same_transaction
mark_prefix 119 A
app_prefix_attempted=$((app_prefix_attempted+1))
if marker_observation=$(app_psql --single-transaction -qAt -c "$app_119_pre_sql" -f - -c "select 'HYPOU_J54_SOURCE_OK'" -c "$app_119_post_sql" < supabase/migrations/20260714100000_backfill_active_profiles_onboarding.sql 2>/dev/null | python3 -I -B .github/hypou-disposable-backend/j54-marker-parser.py 2>/dev/null); then
  app_119_pipeline_ok=true
else
  app_119_pipeline_ok=false
fi
case "$marker_observation" in pre_not_confirmed|pre_confirmed|source_confirmed|post_confirmed|invalid_markers) app_119_marker_state="$marker_observation";; *) app_119_marker_state=invalid_markers;; esac
unset marker_observation
case "$app_119_marker_state:$app_119_pipeline_ok" in
  post_confirmed:true) app_119_commit_outcome=committed;;
  post_confirmed:false) app_119_commit_outcome=commit_or_transport_unconfirmed;;
  source_confirmed:*) app_119_commit_outcome=post_unconfirmed;;
  pre_confirmed:*) app_119_commit_outcome=source_unconfirmed;;
  pre_not_confirmed:*) app_119_commit_outcome=pre_unconfirmed;;
  *) app_119_commit_outcome=invalid_markers;;
esac
stage=app_prefix_ordinal_119_marker_outcome
[[ $app_119_marker_state = post_confirmed && $app_119_pipeline_ok = true && $app_119_commit_outcome = committed ]]
mark_prefix 119 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_119_post
verify_prefix_checkpoint 119
mark_prefix 119 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=119
stage=app_prefix_ordinal_120_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 119 ]]
verify_prefix_pre 119
stage=app_prefix_ordinal_120_metadata_precondition
verify_prefix_checkpoint 119
stage=app_prefix_ordinal_120_file
mark_prefix 120 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260726120000_missed_call_caller_name.sql >/dev/null 2>&1
mark_prefix 120 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_120_post
verify_prefix_checkpoint 120
mark_prefix 120 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=120
stage=app_prefix_ordinal_121_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 120 ]]
verify_prefix_pre 120
stage=app_prefix_ordinal_121_metadata_precondition
verify_prefix_checkpoint 120
stage=app_prefix_ordinal_121_focal_scale_absence
v=$(dbread "select not exists(select 1 from pg_attribute where attrelid='public.item_images'::regclass and attname='focal_scale' and not attisdropped) and not exists(select 1 from pg_constraint where conrelid='public.item_images'::regclass and conname='item_images_focal_scale_range')")
[[ $v = t ]]
stage=app_prefix_ordinal_121_file
mark_prefix 121 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260729210000_add_item_image_focal_scale.sql >/dev/null 2>&1
mark_prefix 121 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_121_post
verify_prefix_checkpoint 121
mark_prefix 121 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=121
stage=app_prefix_ordinal_122_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 121 ]]
verify_prefix_pre 121
stage=app_prefix_ordinal_122_metadata_precondition
verify_prefix_checkpoint 121
stage=app_prefix_ordinal_122_file
mark_prefix 122 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260730100000_fix_ios_missed_call_delivery.sql >/dev/null 2>&1
mark_prefix 122 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_122_post
verify_prefix_checkpoint 122
mark_prefix 122 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=122
stage=app_prefix_ordinal_123_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 122 ]]
verify_prefix_pre 122
stage=app_prefix_ordinal_123_metadata_precondition
verify_prefix_checkpoint 122
stage=app_prefix_ordinal_123_file
mark_prefix 123 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260815190000_create_beta_testers.sql >/dev/null 2>&1
mark_prefix 123 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_123_post
verify_prefix_checkpoint 123
mark_prefix 123 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=123
stage=app_prefix_ordinal_124_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 123 ]]
verify_prefix_pre 123
stage=app_prefix_ordinal_124_metadata_precondition
verify_prefix_checkpoint 123
stage=app_prefix_ordinal_124_identity_absence
verify_app_public_sequences_empty
v=$(dbread "select to_regclass('public.observability_events') is null and to_regclass('public.observability_events_id_seq') is null")
[[ $v = t ]]
stage=app_prefix_ordinal_124_file
mark_prefix 124 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260815213000_add_observability_events.sql >/dev/null 2>&1
mark_prefix 124 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_124_post
verify_prefix_checkpoint 124
mark_prefix 124 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=124
stage=app_prefix_ordinal_125_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 124 ]]
verify_prefix_pre 124
stage=app_prefix_ordinal_125_metadata_precondition
verify_prefix_checkpoint 124
stage=app_prefix_ordinal_125_file
mark_prefix 125 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260820120000_admin_metrics_and_governance.sql >/dev/null 2>&1
mark_prefix 125 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_125_post
verify_prefix_checkpoint 125
mark_prefix 125 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=125
stage=app_prefix_ordinal_126_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 125 ]]
verify_prefix_pre 125
stage=app_prefix_ordinal_126_metadata_precondition
verify_prefix_checkpoint 125
stage=app_prefix_ordinal_126_file
mark_prefix 126 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260820130000_admin_operations_and_product_events.sql >/dev/null 2>&1
mark_prefix 126 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_126_post
verify_prefix_checkpoint 126
mark_prefix 126 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=126
stage=app_prefix_ordinal_127_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 126 ]]
verify_prefix_pre 126
stage=app_prefix_ordinal_127_metadata_precondition
verify_prefix_checkpoint 126
stage=app_prefix_ordinal_127_file
mark_prefix 127 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260820131500_admin_staff_access_and_signup_events.sql >/dev/null 2>&1
mark_prefix 127 C
app_prefix_committed=$((app_prefix_committed+1))
stage=app_prefix_ordinal_127_post
verify_prefix_checkpoint 127
mark_prefix 127 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=127
stage=app_prefix_ordinal_128_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 127 ]]
verify_prefix_pre 127
verify_prefix_checkpoint 127
stage=app_prefix_ordinal_128_anchor_admission
python3 -I -B .github/hypou-disposable-backend/j57-anchor-stream.py proof 128 >/dev/null 2>&1
app_d128_source_sha=2516f62a59366e7a22828a9ca1788c23fd941fec2302fc9b17f47a00ee070334
app_d128_candidate_sha=734cabb65aab2b23b74492b2337638384d78fe8b653dad61d7eb446bf07fee40
mark_prefix 128 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_d128_attempted=true
python3 -I -B .github/hypou-disposable-backend/j57-anchor-stream.py stream 128 2>/dev/null | app_psql --single-transaction -f - >/dev/null 2>&1
mark_prefix 128 C
app_d128_committed=true
app_prefix_committed=$((app_prefix_committed+1))
verify_prefix_checkpoint 128
mark_prefix 128 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=128
app_d128_verified=true
stage=app_prefix_ordinal_129_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 128 ]]
verify_prefix_pre 128
verify_prefix_checkpoint 128
mark_prefix 129 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260820134000_audit_staff_mutations.sql >/dev/null 2>&1
mark_prefix 129 C
app_prefix_committed=$((app_prefix_committed+1))
verify_prefix_checkpoint 129
mark_prefix 129 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=129
stage=app_prefix_ordinal_130_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 129 ]]
verify_prefix_pre 129
verify_prefix_checkpoint 129
app_130_pre_sql="select 'HYPOU_J57_PRE_OK' where 1 / (case when (select count(*) from public.acquisition_attribution)=0 and (select count(*) from public.admin_audit_logs)=0 and (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.marketing_spend)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.nps_responses)=0 and (select count(*) from public.observability_events)=0 and (select count(*) from public.product_events)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.user_suspensions)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0 and (select count(*) from auth.audit_log_entries)=0 and (select count(*) from auth.flow_state)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.instances)=0 and (select count(*) from auth.mfa_amr_claims)=0 and (select count(*) from auth.mfa_challenges)=0 and (select count(*) from auth.mfa_factors)=0 and (select count(*) from auth.oauth_clients)=0 and (select count(*) from auth.one_time_tokens)=0 and (select count(*) from auth.refresh_tokens)=0 and (select count(*) from auth.saml_providers)=0 and (select count(*) from auth.saml_relay_states)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.sso_domains)=0 and (select count(*) from auth.sso_providers)=0 and (select count(*) from auth.users)=0 and (select count(*) from storage.buckets_analytics)=0 and (select count(*) from storage.objects)=0 and (select count(*) from storage.s3_multipart_uploads)=0 and (select count(*) from storage.s3_multipart_uploads_parts)=0 and to_regclass('storage.prefixes') is null and (select count(*) from storage.buckets)=4 and current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['public','extensions']::name[] and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where pid<>pg_backend_pid() and (backend_type='client backend' or client_addr is not null or backend_type ~* 'pg_net|pg_cron|logical replication worker')) and not exists(select 1 from pg_listening_channels()) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null) and not exists(select 1 from pg_extension where extname in ('pg_net','pg_cron')) and to_regclass('net.http_request_queue') is null and to_regclass('net._http_response') is null and to_regclass('cron.job') is null and to_regclass('cron.job_run_details') is null and not exists(select 1 from pg_constraint where contype='f' and confrelid='public.waitlist'::regclass) and not exists(select 1 from pg_rewrite where ev_class='public.waitlist'::regclass) and not exists(select 1 from pg_trigger where tgrelid='public.waitlist'::regclass and not tgisinternal and (tgtype::integer & 1)=0) then 1 else 0 end)=1"
app_130_post_sql="select 'HYPOU_J57_POST_OK' where 1 / (case when (select count(*) from public.acquisition_attribution)=0 and (select count(*) from public.admin_audit_logs)=0 and (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.marketing_spend)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.nps_responses)=0 and (select count(*) from public.observability_events)=0 and (select count(*) from public.product_events)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.user_suspensions)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0 and (select count(*) from auth.audit_log_entries)=0 and (select count(*) from auth.flow_state)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.instances)=0 and (select count(*) from auth.mfa_amr_claims)=0 and (select count(*) from auth.mfa_challenges)=0 and (select count(*) from auth.mfa_factors)=0 and (select count(*) from auth.oauth_clients)=0 and (select count(*) from auth.one_time_tokens)=0 and (select count(*) from auth.refresh_tokens)=0 and (select count(*) from auth.saml_providers)=0 and (select count(*) from auth.saml_relay_states)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.sso_domains)=0 and (select count(*) from auth.sso_providers)=0 and (select count(*) from auth.users)=0 and (select count(*) from storage.buckets_analytics)=0 and (select count(*) from storage.objects)=0 and (select count(*) from storage.s3_multipart_uploads)=0 and (select count(*) from storage.s3_multipart_uploads_parts)=0 and to_regclass('storage.prefixes') is null and (select count(*) from storage.buckets)=4 and current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['public','extensions']::name[] and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where pid<>pg_backend_pid() and (backend_type='client backend' or client_addr is not null or backend_type ~* 'pg_net|pg_cron|logical replication worker')) and not exists(select 1 from pg_listening_channels()) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null) and not exists(select 1 from pg_extension where extname in ('pg_net','pg_cron')) and to_regclass('net.http_request_queue') is null and to_regclass('net._http_response') is null and to_regclass('cron.job') is null and to_regclass('cron.job_run_details') is null and not exists(select 1 from pg_constraint where contype='f' and confrelid='public.waitlist'::regclass) and not exists(select 1 from pg_rewrite where ev_class='public.waitlist'::regclass) and not exists(select 1 from pg_trigger where tgrelid='public.waitlist'::regclass and not tgisinternal and (tgtype::integer & 1)=0) then 1 else 0 end)=1"
mark_prefix 130 A
app_prefix_attempted=$((app_prefix_attempted+1))
if marker_observation=$(app_psql --single-transaction -qAt -c "$app_130_pre_sql" -f - -c "select 'HYPOU_J57_SOURCE_OK'" -c "$app_130_post_sql" < supabase/migrations/20260820135000_waitlist_conversion_tracking.sql 2>/dev/null | python3 -I -B .github/hypou-disposable-backend/j57-marker-parser.py 2>/dev/null); then
  app_130_pipeline_ok=true
else
  app_130_pipeline_ok=false
fi
case "$marker_observation" in pre_not_confirmed|pre_confirmed|source_confirmed|post_confirmed|invalid_markers) app_130_marker_state="$marker_observation";; *) app_130_marker_state=invalid_markers;; esac
unset marker_observation
case "$app_130_marker_state:$app_130_pipeline_ok" in
  post_confirmed:true) app_130_commit_outcome=committed;;
  post_confirmed:false) app_130_commit_outcome=commit_or_transport_unconfirmed;;
  source_confirmed:*) app_130_commit_outcome=post_unconfirmed;;
  pre_confirmed:*) app_130_commit_outcome=source_unconfirmed;;
  pre_not_confirmed:*) app_130_commit_outcome=pre_unconfirmed;;
  *) app_130_commit_outcome=invalid_markers;;
esac
stage=app_prefix_ordinal_130_marker_outcome
[[ $app_130_marker_state = post_confirmed && $app_130_pipeline_ok = true && $app_130_commit_outcome = committed ]]
mark_prefix 130 C
app_prefix_committed=$((app_prefix_committed+1))
verify_prefix_checkpoint 130
mark_prefix 130 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=130
stage=app_prefix_ordinal_131_explicit_omission
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 130 ]]
verify_prefix_pre 130
verify_prefix_checkpoint 130
verify_prefix_checkpoint 131
mark_prefix 131 O
app_prefix_omitted=$((app_prefix_omitted+1))
app_131_candidate_sha=01ba4719c80b6fe911b091a7c05124b64eeece964e09c058ef8f9805daca546b
app_131_omission=true
app_prefix_last_verified=131
stage=app_prefix_ordinal_132_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 131 ]]
verify_prefix_pre 131
verify_prefix_checkpoint 131
mark_prefix 132 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260827000000_add_product_tutorial_events.sql >/dev/null 2>&1
mark_prefix 132 C
app_prefix_committed=$((app_prefix_committed+1))
verify_prefix_checkpoint 132
mark_prefix 132 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=132
stage=app_prefix_ordinal_133_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 132 ]]
verify_prefix_pre 132
verify_prefix_checkpoint 132
app_133_pre_sql="select 'HYPOU_J58_PRE_OK' where 1 / (case when (select count(*) from public.acquisition_attribution)=0 and (select count(*) from public.admin_audit_logs)=0 and (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.marketing_spend)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.nps_responses)=0 and (select count(*) from public.observability_events)=0 and (select count(*) from public.product_events)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.user_suspensions)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0 and (select count(*) from auth.audit_log_entries)=0 and (select count(*) from auth.flow_state)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.instances)=0 and (select count(*) from auth.mfa_amr_claims)=0 and (select count(*) from auth.mfa_challenges)=0 and (select count(*) from auth.mfa_factors)=0 and (select count(*) from auth.oauth_clients)=0 and (select count(*) from auth.one_time_tokens)=0 and (select count(*) from auth.refresh_tokens)=0 and (select count(*) from auth.saml_providers)=0 and (select count(*) from auth.saml_relay_states)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.sso_domains)=0 and (select count(*) from auth.sso_providers)=0 and (select count(*) from auth.users)=0 and (select count(*) from storage.buckets_analytics)=0 and (select count(*) from storage.objects)=0 and (select count(*) from storage.s3_multipart_uploads)=0 and (select count(*) from storage.s3_multipart_uploads_parts)=0 and to_regclass('storage.prefixes') is null and (select count(*) from storage.buckets)=4 and current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['public','extensions']::name[] and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where pid<>pg_backend_pid() and (backend_type='client backend' or client_addr is not null or backend_type ~* 'pg_net|pg_cron|logical replication worker')) and not exists(select 1 from pg_listening_channels()) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null) and not exists(select 1 from pg_extension where extname in ('pg_net','pg_cron')) and to_regclass('net.http_request_queue') is null and to_regclass('net._http_response') is null and to_regclass('cron.job') is null and to_regclass('cron.job_run_details') is null and not exists(select 1 from pg_constraint where contype='f' and confrelid='public.profiles'::regclass) and not exists(select 1 from pg_rewrite where ev_class='public.profiles'::regclass) and not exists(select 1 from pg_trigger where tgrelid='public.profiles'::regclass and not tgisinternal and (tgtype::integer & 1)=0) then 1 else 0 end)=1"
app_133_post_sql="select 'HYPOU_J58_POST_OK' where 1 / (case when (select count(*) from public.acquisition_attribution)=0 and (select count(*) from public.admin_audit_logs)=0 and (select count(*) from public.ai_validation_throttle)=0 and (select count(*) from public.beta_testers)=0 and (select count(*) from public.blocked_users)=0 and (select count(*) from public.call_sessions)=0 and (select count(*) from public.conversation_archives)=0 and (select count(*) from public.conversation_hype_states)=0 and (select count(*) from public.conversations)=0 and (select count(*) from public.device_tokens)=0 and (select count(*) from public.favorites)=0 and (select count(*) from public.incident_updates)=0 and (select count(*) from public.item_images)=0 and (select count(*) from public.item_videos)=0 and (select count(*) from public.items)=0 and (select count(*) from public.marketing_spend)=0 and (select count(*) from public.match_items)=0 and (select count(*) from public.matches)=0 and (select count(*) from public.messages)=0 and (select count(*) from public.notifications)=0 and (select count(*) from public.nps_responses)=0 and (select count(*) from public.observability_events)=0 and (select count(*) from public.product_events)=0 and (select count(*) from public.profiles)=0 and (select count(*) from public.ratings)=0 and (select count(*) from public.reports)=0 and (select count(*) from public.site_settings)=0 and (select count(*) from public.swipes)=0 and (select count(*) from public.system_incidents)=0 and (select count(*) from public.uptime_checks)=0 and (select count(*) from public.user_app_presence)=0 and (select count(*) from public.user_categories)=0 and (select count(*) from public.user_roles)=0 and (select count(*) from public.user_suspensions)=0 and (select count(*) from public.video_likes)=0 and (select count(*) from public.waitlist)=0 and (select count(*) from auth.audit_log_entries)=0 and (select count(*) from auth.flow_state)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.instances)=0 and (select count(*) from auth.mfa_amr_claims)=0 and (select count(*) from auth.mfa_challenges)=0 and (select count(*) from auth.mfa_factors)=0 and (select count(*) from auth.oauth_clients)=0 and (select count(*) from auth.one_time_tokens)=0 and (select count(*) from auth.refresh_tokens)=0 and (select count(*) from auth.saml_providers)=0 and (select count(*) from auth.saml_relay_states)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.sso_domains)=0 and (select count(*) from auth.sso_providers)=0 and (select count(*) from auth.users)=0 and (select count(*) from storage.buckets_analytics)=0 and (select count(*) from storage.objects)=0 and (select count(*) from storage.s3_multipart_uploads)=0 and (select count(*) from storage.s3_multipart_uploads_parts)=0 and to_regclass('storage.prefixes') is null and (select count(*) from storage.buckets)=4 and current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['public','extensions']::name[] and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where pid<>pg_backend_pid() and (backend_type='client backend' or client_addr is not null or backend_type ~* 'pg_net|pg_cron|logical replication worker')) and not exists(select 1 from pg_listening_channels()) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null) and not exists(select 1 from pg_extension where extname in ('pg_net','pg_cron')) and to_regclass('net.http_request_queue') is null and to_regclass('net._http_response') is null and to_regclass('cron.job') is null and to_regclass('cron.job_run_details') is null and not exists(select 1 from pg_constraint where contype='f' and confrelid='public.profiles'::regclass) and not exists(select 1 from pg_rewrite where ev_class='public.profiles'::regclass) and not exists(select 1 from pg_trigger where tgrelid='public.profiles'::regclass and not tgisinternal and (tgtype::integer & 1)=0) then 1 else 0 end)=1"
mark_prefix 133 A
app_prefix_attempted=$((app_prefix_attempted+1))
if marker_observation=$(app_psql --single-transaction -qAt -c "$app_133_pre_sql" -f - -c "select 'HYPOU_J58_SOURCE_OK'" -c "$app_133_post_sql" < supabase/migrations/20260828000000_add_product_tour_completion.sql 2>/dev/null | python3 -I -B .github/hypou-disposable-backend/j58-marker-parser.py 2>/dev/null); then
  app_133_pipeline_ok=true
else
  app_133_pipeline_ok=false
fi
case "$marker_observation" in pre_not_confirmed|pre_confirmed|source_confirmed|post_confirmed|invalid_markers) app_133_marker_state="$marker_observation";; *) app_133_marker_state=invalid_markers;; esac
unset marker_observation
case "$app_133_marker_state:$app_133_pipeline_ok" in
  post_confirmed:true) app_133_commit_outcome=committed;;
  post_confirmed:false) app_133_commit_outcome=commit_or_transport_unconfirmed;;
  source_confirmed:*) app_133_commit_outcome=post_unconfirmed;;
  pre_confirmed:*) app_133_commit_outcome=source_unconfirmed;;
  pre_not_confirmed:*) app_133_commit_outcome=pre_unconfirmed;;
  *) app_133_commit_outcome=invalid_markers;;
esac
stage=app_prefix_ordinal_133_marker_outcome
[[ $app_133_marker_state = post_confirmed && $app_133_pipeline_ok = true && $app_133_commit_outcome = committed ]]
mark_prefix 133 C
app_prefix_committed=$((app_prefix_committed+1))
verify_prefix_checkpoint 133
mark_prefix 133 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=133
stage=app_prefix_ordinal_134_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 133 ]]
verify_prefix_pre 133
verify_prefix_checkpoint 133
stage=app_prefix_ordinal_134_dependency_guard
v=$(app_psql -At -c "select to_regprocedure('public.register_beta_tester(text,text,text,boolean)') is not null and (select count(*) from pg_proc p join pg_namespace ns on ns.oid=p.pronamespace where ns.nspname='public' and p.proname='register_beta_tester')=1 and not exists(select 1 from pg_depend where refclassid='pg_proc'::regclass and refobjid=to_regprocedure('public.register_beta_tester(text,text,text,boolean)'))")
[[ $v = t ]]
mark_prefix 134 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260902150000_add_beta_tester_platform.sql >/dev/null 2>&1
mark_prefix 134 C
app_prefix_committed=$((app_prefix_committed+1))
verify_prefix_checkpoint 134
mark_prefix 134 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=134
stage=app_prefix_ordinal_135_file
python3 -I -B .github/hypou-disposable-backend/j58-prefix-check.py sources >/dev/null 2>&1
[[ $app_prefix_last_verified = 134 ]]
verify_prefix_pre 134
verify_prefix_checkpoint 134
stage=app_prefix_ordinal_135_dependency_guard
v=$(app_psql -At -c "select to_regprocedure('public.register_beta_tester(text,text,boolean)') is not null and (select count(*) from pg_proc p join pg_namespace ns on ns.oid=p.pronamespace where ns.nspname='public' and p.proname='register_beta_tester')=1 and not exists(select 1 from pg_depend where refclassid='pg_proc'::regclass and refobjid=to_regprocedure('public.register_beta_tester(text,text,boolean)'))")
[[ $v = t ]]
mark_prefix 135 A
app_prefix_attempted=$((app_prefix_attempted+1))
app_psql --single-transaction -f - < supabase/migrations/20260902230000_add_beta_tester_name.sql >/dev/null 2>&1
mark_prefix 135 C
app_prefix_committed=$((app_prefix_committed+1))
verify_prefix_checkpoint 135
mark_prefix 135 V
app_prefix_metadata_verified=$((app_prefix_metadata_verified+1))
app_prefix_last_verified=135
[[ $app_prefix_last_verified = 135 && $app_prefix_attempted = 69 && $app_prefix_committed = 69 && $app_prefix_metadata_verified = 69 && $app_prefix_omitted = 62 ]]
[[ $app_prefix_states = VOVOVOVOOOOOOOOVOOOVOVOVOVOVOVOVOVOVOVOVOOOVOVOVOOOVOVOVOVOVOVOVOVOOOOOVOVOVOVOVOVOVOVOVOVOVOVOVOVOOOVOVOVOVVVVVVVVVVVVVVVVVVVVVVVOVVVV ]]
[[ $app_102_marker_state = post_confirmed && $app_102_pipeline_ok = true && $app_102_commit_outcome = committed ]]
[[ $app_119_marker_state = post_confirmed && $app_119_pipeline_ok = true && $app_119_commit_outcome = committed ]]
[[ $app_130_marker_state = post_confirmed && $app_130_pipeline_ok = true && $app_130_commit_outcome = committed ]]
[[ $app_notify109_pre_verified = true && $app_notify109_committed = true && $app_notify109_post_verified = true ]]
[[ $app_derivative_attempted = true && $app_derivative_committed = true && $app_derivative_verified = true ]]
[[ $app_d90_attempted = true && $app_d90_committed = true && $app_d90_verified = true && $app_d92_attempted = true && $app_d92_committed = true && $app_d92_verified = true && $app_d112_attempted = true && $app_d112_committed = true && $app_d112_verified = true && $app_d115_attempted = true && $app_d115_committed = true && $app_d115_verified = true && $app_d128_attempted = true && $app_d128_committed = true && $app_d128_verified = true && $app_no_pgnet_verified = true && $app_no_pgcron_verified = true ]]
[[ $app_131_omission = true && $app_133_marker_state = post_confirmed && $app_133_pipeline_ok = true && $app_133_commit_outcome = committed ]]
stage=j59_baseline_observation
[[ ${j59_stock_exact:-false} = true && $app_prefix_last_verified = 135 && $app_prefix_metadata_verified = 69 ]]
j59_result=$(app_psql -qAt -f - 2>/dev/null <<'OBS135_READONLY' | python3 -I -B -c '"""Bounded subprocess stdout filter. No observed field interpolated in error messages."""
import json,sys,hashlib
from pathlib import Path
LIMIT=2_000_000
def ok(v):
 if not v:raise ValueError('"'"'HOLD'"'"')
def num(x,low,hi):ok(type(x) is int and low<=x<=hi)
def seq(a,lo,hi):ok(type(a) is list and lo<=len(a)<=hi)
def validate(raw):
 ok(len(raw)<=LIMIT and raw.endswith(b'"'"'\n'"'"') and raw.count(b'"'"'\n'"'"')==1)
 doc=json.loads(raw);seq(doc,4,4);tag,objs,defaults,cols=doc
 ok(tag=='"'"'OBS135-v1'"'"');seq(objs,354,354);seq(defaults,0,64);seq(cols,14,64)
 anchor=b'"'"'{"262":[[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"263":[[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"264":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"265":[[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"268":[[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"271":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"280":[[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"281":[[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"282":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"288":[[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"292":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"293":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"294":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"295":[[2,2,10,false],[4,2,10,false],[5,2,10,false]],"299":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"300":[[2,2,10,false],[4,2,10,false],[5,2,10,false]],"301":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"302":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"303":[[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"304":[[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"305":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"306":[[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"307":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"308":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"312":[[1,2,10,false],[2,2,10,false],[3,2,10,false],[4,2,10,false],[5,2,10,false]],"316":[[2,2,1,false],[2,2,3,false],[2,2,9,false],[3,2,1,false],[3,2,3,false],[3,2,9,false],[4,2,1,false],[4,2,3,false],[4,2,9,false],[5,2,1,false],[5,2,3,false],[5,2,9,false]],"317":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"318":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"319":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"320":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"323":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"324":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"332":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"337":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"338":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"339":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"347":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"350":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]],"353":[[2,2,1,false],[2,2,2,false],[2,2,3,false],[2,2,4,false],[2,2,5,false],[2,2,6,false],[2,2,7,false],[2,2,8,false],[3,2,1,false],[3,2,2,false],[3,2,3,false],[3,2,4,false],[3,2,5,false],[3,2,6,false],[3,2,7,false],[3,2,8,false],[4,2,1,false],[4,2,2,false],[4,2,3,false],[4,2,4,false],[4,2,5,false],[4,2,6,false],[4,2,7,false],[4,2,8,false],[5,2,1,false],[5,2,2,false],[5,2,3,false],[5,2,4,false],[5,2,5,false],[5,2,6,false],[5,2,7,false],[5,2,8,false]]}\n'"'"'
 ok(hashlib.sha256(anchor).hexdigest()=='"'"'74b062e168b9b59cc459844ec15a3a89c6d0d501fb4564858260526529029227'"'"')
 known=json.loads(anchor)
 def check_acl(r):
  seq(r,3,3);owner,state,entries=r;num(owner,2,10);num(state,0,2);seq(entries,0,256)
  ok(bool(entries)==(state==2));last=None
  for atom in entries:
   seq(atom,4,4);g,h,p,b=atom;num(g,1,10);num(h,2,10);num(p,1,13);ok(type(b) is bool)
   ok(last is None or last<atom);last=atom
 for i,r in enumerate(objs):
  check_acl(r)
  if str(i) in known:ok(r[1]==2 and r[2]==known[str(i)])
 last=None
 for a in defaults:
  seq(a,3,3);scope,typ,acl=a;num(scope,0,1);num(typ,1,5);check_acl(acl)
  k=(scope,acl[0],typ);ok(last is None or last<k);last=k
 seen=set()
 for i,a in enumerate(cols,1):
  seq(a,3,3);pos,c,d=a;num(pos,i,i);num(c,0,14);num(d,0,5)
  if c:ok(c not in seen);seen.add(c)
  ok(d in ({4:{1},5:{1},6:{2},7:{2},8:{0,5},9:{0,5},10:{0,5},11:{3},12:{4}}.get(c,{0})))
 ok(len(seen)==14)
 return (json.dumps(doc,separators=('"'"','"'"','"'"':'"'"'),allow_nan=False)+'"'"'\n'"'"').encode()
if __name__=='"'"'__main__'"'"':
 try:out=validate(sys.stdin.buffer.read(LIMIT+1))
 except (ValueError,TypeError,OSError,RecursionError):sys.exit('"'"'HOLD'"'"')
 sys.stdout.buffer.write(out)
' 2>/dev/null
BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
SET LOCAL search_path=pg_catalog;
SET LOCAL statement_timeout='12s';
SET LOCAL lock_timeout='2s';
WITH wanted(i,ident,expected) AS (VALUES
(0,'["column","public","acquisition_attribution","campaign"]'::jsonb,NULL::jsonb),
(1,'["column","public","acquisition_attribution","captured_at"]'::jsonb,NULL::jsonb),
(2,'["column","public","acquisition_attribution","medium"]'::jsonb,NULL::jsonb),
(3,'["column","public","acquisition_attribution","source"]'::jsonb,NULL::jsonb),
(4,'["column","public","acquisition_attribution","user_id"]'::jsonb,NULL::jsonb),
(5,'["column","public","admin_audit_logs","action"]'::jsonb,NULL::jsonb),
(6,'["column","public","admin_audit_logs","actor_id"]'::jsonb,NULL::jsonb),
(7,'["column","public","admin_audit_logs","created_at"]'::jsonb,NULL::jsonb),
(8,'["column","public","admin_audit_logs","id"]'::jsonb,NULL::jsonb),
(9,'["column","public","admin_audit_logs","metadata"]'::jsonb,NULL::jsonb),
(10,'["column","public","admin_audit_logs","target_id"]'::jsonb,NULL::jsonb),
(11,'["column","public","ai_validation_throttle","created_at"]'::jsonb,NULL::jsonb),
(12,'["column","public","ai_validation_throttle","id"]'::jsonb,NULL::jsonb),
(13,'["column","public","ai_validation_throttle","user_id"]'::jsonb,NULL::jsonb),
(14,'["column","public","beta_testers","created_at"]'::jsonb,NULL::jsonb),
(15,'["column","public","beta_testers","email"]'::jsonb,NULL::jsonb),
(16,'["column","public","beta_testers","first_name"]'::jsonb,NULL::jsonb),
(17,'["column","public","beta_testers","id"]'::jsonb,NULL::jsonb),
(18,'["column","public","beta_testers","invited_at"]'::jsonb,NULL::jsonb),
(19,'["column","public","beta_testers","last_name"]'::jsonb,NULL::jsonb),
(20,'["column","public","beta_testers","platform"]'::jsonb,NULL::jsonb),
(21,'["column","public","beta_testers","privacy_accepted_at"]'::jsonb,NULL::jsonb),
(22,'["column","public","blocked_users","blocked_id"]'::jsonb,NULL::jsonb),
(23,'["column","public","blocked_users","blocker_id"]'::jsonb,NULL::jsonb),
(24,'["column","public","blocked_users","created_at"]'::jsonb,NULL::jsonb),
(25,'["column","public","blocked_users","id"]'::jsonb,NULL::jsonb),
(26,'["column","public","call_sessions","accepted_at"]'::jsonb,NULL::jsonb),
(27,'["column","public","call_sessions","callee_id"]'::jsonb,NULL::jsonb),
(28,'["column","public","call_sessions","caller_id"]'::jsonb,NULL::jsonb),
(29,'["column","public","call_sessions","conversation_id"]'::jsonb,NULL::jsonb),
(30,'["column","public","call_sessions","created_at"]'::jsonb,NULL::jsonb),
(31,'["column","public","call_sessions","duration_seconds"]'::jsonb,NULL::jsonb),
(32,'["column","public","call_sessions","ended_at"]'::jsonb,NULL::jsonb),
(33,'["column","public","call_sessions","id"]'::jsonb,NULL::jsonb),
(34,'["column","public","call_sessions","kind"]'::jsonb,NULL::jsonb),
(35,'["column","public","call_sessions","room_name"]'::jsonb,NULL::jsonb),
(36,'["column","public","call_sessions","started_at"]'::jsonb,NULL::jsonb),
(37,'["column","public","call_sessions","status"]'::jsonb,NULL::jsonb),
(38,'["column","public","call_sessions","updated_at"]'::jsonb,NULL::jsonb),
(39,'["column","public","conversation_archives","archived_at"]'::jsonb,NULL::jsonb),
(40,'["column","public","conversation_archives","conversation_id"]'::jsonb,NULL::jsonb),
(41,'["column","public","conversation_archives","user_id"]'::jsonb,NULL::jsonb),
(42,'["column","public","conversation_hype_states","conversation_id"]'::jsonb,NULL::jsonb),
(43,'["column","public","conversation_hype_states","opened_at"]'::jsonb,NULL::jsonb),
(44,'["column","public","conversation_hype_states","user_id"]'::jsonb,NULL::jsonb),
(45,'["column","public","conversations","created_at"]'::jsonb,NULL::jsonb),
(46,'["column","public","conversations","id"]'::jsonb,NULL::jsonb),
(47,'["column","public","conversations","match_id"]'::jsonb,NULL::jsonb),
(48,'["column","public","device_tokens","created_at"]'::jsonb,NULL::jsonb),
(49,'["column","public","device_tokens","id"]'::jsonb,NULL::jsonb),
(50,'["column","public","device_tokens","platform"]'::jsonb,NULL::jsonb),
(51,'["column","public","device_tokens","token"]'::jsonb,NULL::jsonb),
(52,'["column","public","device_tokens","updated_at"]'::jsonb,NULL::jsonb),
(53,'["column","public","device_tokens","user_id"]'::jsonb,NULL::jsonb),
(54,'["column","public","favorites","created_at"]'::jsonb,NULL::jsonb),
(55,'["column","public","favorites","id"]'::jsonb,NULL::jsonb),
(56,'["column","public","favorites","item_id"]'::jsonb,NULL::jsonb),
(57,'["column","public","favorites","user_id"]'::jsonb,NULL::jsonb),
(58,'["column","public","incident_updates","created_at"]'::jsonb,NULL::jsonb),
(59,'["column","public","incident_updates","created_by"]'::jsonb,NULL::jsonb),
(60,'["column","public","incident_updates","id"]'::jsonb,NULL::jsonb),
(61,'["column","public","incident_updates","incident_id"]'::jsonb,NULL::jsonb),
(62,'["column","public","incident_updates","message"]'::jsonb,NULL::jsonb),
(63,'["column","public","incident_updates","status"]'::jsonb,NULL::jsonb),
(64,'["column","public","item_images","created_at"]'::jsonb,NULL::jsonb),
(65,'["column","public","item_images","focal_scale"]'::jsonb,NULL::jsonb),
(66,'["column","public","item_images","focal_x"]'::jsonb,NULL::jsonb),
(67,'["column","public","item_images","focal_y"]'::jsonb,NULL::jsonb),
(68,'["column","public","item_images","id"]'::jsonb,NULL::jsonb),
(69,'["column","public","item_images","image_url"]'::jsonb,NULL::jsonb),
(70,'["column","public","item_images","item_id"]'::jsonb,NULL::jsonb),
(71,'["column","public","item_images","position"]'::jsonb,NULL::jsonb),
(72,'["column","public","item_videos","created_at"]'::jsonb,NULL::jsonb),
(73,'["column","public","item_videos","duration_seconds"]'::jsonb,NULL::jsonb),
(74,'["column","public","item_videos","id"]'::jsonb,NULL::jsonb),
(75,'["column","public","item_videos","item_id"]'::jsonb,NULL::jsonb),
(76,'["column","public","item_videos","like_count"]'::jsonb,NULL::jsonb),
(77,'["column","public","item_videos","thumbnail_url"]'::jsonb,NULL::jsonb),
(78,'["column","public","item_videos","user_id"]'::jsonb,NULL::jsonb),
(79,'["column","public","item_videos","video_url"]'::jsonb,NULL::jsonb),
(80,'["column","public","item_videos","view_count"]'::jsonb,NULL::jsonb),
(81,'["column","public","items","category"]'::jsonb,NULL::jsonb),
(82,'["column","public","items","condition"]'::jsonb,NULL::jsonb),
(83,'["column","public","items","created_at"]'::jsonb,NULL::jsonb),
(84,'["column","public","items","deleted_at"]'::jsonb,NULL::jsonb),
(85,'["column","public","items","description"]'::jsonb,NULL::jsonb),
(86,'["column","public","items","id"]'::jsonb,NULL::jsonb),
(87,'["column","public","items","location"]'::jsonb,NULL::jsonb),
(88,'["column","public","items","margin_down"]'::jsonb,NULL::jsonb),
(89,'["column","public","items","margin_up"]'::jsonb,NULL::jsonb),
(90,'["column","public","items","market_value"]'::jsonb,NULL::jsonb),
(91,'["column","public","items","name"]'::jsonb,NULL::jsonb),
(92,'["column","public","items","status"]'::jsonb,NULL::jsonb),
(93,'["column","public","items","updated_at"]'::jsonb,NULL::jsonb),
(94,'["column","public","items","user_id"]'::jsonb,NULL::jsonb),
(95,'["column","public","marketing_spend","amount_cents"]'::jsonb,NULL::jsonb),
(96,'["column","public","marketing_spend","created_at"]'::jsonb,NULL::jsonb),
(97,'["column","public","marketing_spend","created_by"]'::jsonb,NULL::jsonb),
(98,'["column","public","marketing_spend","currency"]'::jsonb,NULL::jsonb),
(99,'["column","public","marketing_spend","id"]'::jsonb,NULL::jsonb),
(100,'["column","public","marketing_spend","period_end"]'::jsonb,NULL::jsonb),
(101,'["column","public","marketing_spend","period_start"]'::jsonb,NULL::jsonb),
(102,'["column","public","marketing_spend","source"]'::jsonb,NULL::jsonb),
(103,'["column","public","match_items","created_at"]'::jsonb,NULL::jsonb),
(104,'["column","public","match_items","id"]'::jsonb,NULL::jsonb),
(105,'["column","public","match_items","item_id"]'::jsonb,NULL::jsonb),
(106,'["column","public","match_items","match_id"]'::jsonb,NULL::jsonb),
(107,'["column","public","match_items","side"]'::jsonb,NULL::jsonb),
(108,'["column","public","match_items","user_id"]'::jsonb,NULL::jsonb),
(109,'["column","public","matches","cancellation_reason"]'::jsonb,NULL::jsonb),
(110,'["column","public","matches","cancelled_at"]'::jsonb,NULL::jsonb),
(111,'["column","public","matches","cancelled_by"]'::jsonb,NULL::jsonb),
(112,'["column","public","matches","cash_amount_cents"]'::jsonb,NULL::jsonb),
(113,'["column","public","matches","cash_payer_user_id"]'::jsonb,NULL::jsonb),
(114,'["column","public","matches","confirmed_by_a"]'::jsonb,NULL::jsonb),
(115,'["column","public","matches","confirmed_by_b"]'::jsonb,NULL::jsonb),
(116,'["column","public","matches","created_at"]'::jsonb,NULL::jsonb),
(117,'["column","public","matches","id"]'::jsonb,NULL::jsonb),
(118,'["column","public","matches","item_a_id"]'::jsonb,NULL::jsonb),
(119,'["column","public","matches","item_b_id"]'::jsonb,NULL::jsonb),
(120,'["column","public","matches","status"]'::jsonb,NULL::jsonb),
(121,'["column","public","matches","updated_at"]'::jsonb,NULL::jsonb),
(122,'["column","public","matches","user_a_id"]'::jsonb,NULL::jsonb),
(123,'["column","public","matches","user_b_id"]'::jsonb,NULL::jsonb),
(124,'["column","public","messages","content"]'::jsonb,NULL::jsonb),
(125,'["column","public","messages","conversation_id"]'::jsonb,NULL::jsonb),
(126,'["column","public","messages","created_at"]'::jsonb,NULL::jsonb),
(127,'["column","public","messages","deleted_at"]'::jsonb,NULL::jsonb),
(128,'["column","public","messages","deleted_by"]'::jsonb,NULL::jsonb),
(129,'["column","public","messages","id"]'::jsonb,NULL::jsonb),
(130,'["column","public","messages","media_url"]'::jsonb,NULL::jsonb),
(131,'["column","public","messages","message_type"]'::jsonb,NULL::jsonb),
(132,'["column","public","messages","read_at"]'::jsonb,NULL::jsonb),
(133,'["column","public","messages","sender_id"]'::jsonb,NULL::jsonb),
(134,'["column","public","notifications","body"]'::jsonb,NULL::jsonb),
(135,'["column","public","notifications","created_at"]'::jsonb,NULL::jsonb),
(136,'["column","public","notifications","data"]'::jsonb,NULL::jsonb),
(137,'["column","public","notifications","id"]'::jsonb,NULL::jsonb),
(138,'["column","public","notifications","read_at"]'::jsonb,NULL::jsonb),
(139,'["column","public","notifications","title"]'::jsonb,NULL::jsonb),
(140,'["column","public","notifications","type"]'::jsonb,NULL::jsonb),
(141,'["column","public","notifications","user_id"]'::jsonb,NULL::jsonb),
(142,'["column","public","nps_responses","comment"]'::jsonb,NULL::jsonb),
(143,'["column","public","nps_responses","created_at"]'::jsonb,NULL::jsonb),
(144,'["column","public","nps_responses","id"]'::jsonb,NULL::jsonb),
(145,'["column","public","nps_responses","score"]'::jsonb,NULL::jsonb),
(146,'["column","public","nps_responses","user_id"]'::jsonb,NULL::jsonb),
(147,'["column","public","observability_events","action"]'::jsonb,NULL::jsonb),
(148,'["column","public","observability_events","app_version"]'::jsonb,NULL::jsonb),
(149,'["column","public","observability_events","created_at"]'::jsonb,NULL::jsonb),
(150,'["column","public","observability_events","duration_ms"]'::jsonb,NULL::jsonb),
(151,'["column","public","observability_events","error_code"]'::jsonb,NULL::jsonb),
(152,'["column","public","observability_events","event"]'::jsonb,NULL::jsonb),
(153,'["column","public","observability_events","function_name"]'::jsonb,NULL::jsonb),
(154,'["column","public","observability_events","http_status"]'::jsonb,NULL::jsonb),
(155,'["column","public","observability_events","id"]'::jsonb,NULL::jsonb),
(156,'["column","public","observability_events","level"]'::jsonb,NULL::jsonb),
(157,'["column","public","observability_events","metadata"]'::jsonb,NULL::jsonb),
(158,'["column","public","observability_events","platform"]'::jsonb,NULL::jsonb),
(159,'["column","public","observability_events","screen"]'::jsonb,NULL::jsonb),
(160,'["column","public","observability_events","source"]'::jsonb,NULL::jsonb),
(161,'["column","public","observability_events","trace_id"]'::jsonb,NULL::jsonb),
(162,'["column","public","observability_events","user_id"]'::jsonb,NULL::jsonb),
(163,'["column","public","product_events","anonymous_id"]'::jsonb,NULL::jsonb),
(164,'["column","public","product_events","app_version"]'::jsonb,NULL::jsonb),
(165,'["column","public","product_events","event_name"]'::jsonb,NULL::jsonb),
(166,'["column","public","product_events","id"]'::jsonb,NULL::jsonb),
(167,'["column","public","product_events","occurred_at"]'::jsonb,NULL::jsonb),
(168,'["column","public","product_events","platform"]'::jsonb,NULL::jsonb),
(169,'["column","public","product_events","properties"]'::jsonb,NULL::jsonb),
(170,'["column","public","product_events","session_id"]'::jsonb,NULL::jsonb),
(171,'["column","public","product_events","user_id"]'::jsonb,NULL::jsonb),
(172,'["column","public","profiles","avatar_url"]'::jsonb,NULL::jsonb),
(173,'["column","public","profiles","bio"]'::jsonb,NULL::jsonb),
(174,'["column","public","profiles","chat_terms_accepted_at"]'::jsonb,NULL::jsonb),
(175,'["column","public","profiles","created_at"]'::jsonb,NULL::jsonb),
(176,'["column","public","profiles","display_name"]'::jsonb,NULL::jsonb),
(177,'["column","public","profiles","id"]'::jsonb,NULL::jsonb),
(178,'["column","public","profiles","latitude"]'::jsonb,NULL::jsonb),
(179,'["column","public","profiles","location"]'::jsonb,NULL::jsonb),
(180,'["column","public","profiles","longitude"]'::jsonb,NULL::jsonb),
(181,'["column","public","profiles","onboarding_completed"]'::jsonb,NULL::jsonb),
(182,'["column","public","profiles","phone"]'::jsonb,NULL::jsonb),
(183,'["column","public","profiles","product_tour_completed_at"]'::jsonb,NULL::jsonb),
(184,'["column","public","profiles","subscription_expires_at"]'::jsonb,NULL::jsonb),
(185,'["column","public","profiles","subscription_tier"]'::jsonb,NULL::jsonb),
(186,'["column","public","profiles","terms_accepted_at"]'::jsonb,NULL::jsonb),
(187,'["column","public","profiles","updated_at"]'::jsonb,NULL::jsonb),
(188,'["column","public","profiles","user_id"]'::jsonb,NULL::jsonb),
(189,'["column","public","public_profiles","avatar_url"]'::jsonb,NULL::jsonb),
(190,'["column","public","public_profiles","bio"]'::jsonb,NULL::jsonb),
(191,'["column","public","public_profiles","created_at"]'::jsonb,NULL::jsonb),
(192,'["column","public","public_profiles","display_name"]'::jsonb,NULL::jsonb),
(193,'["column","public","public_profiles","id"]'::jsonb,NULL::jsonb),
(194,'["column","public","public_profiles","location"]'::jsonb,NULL::jsonb),
(195,'["column","public","public_profiles","onboarding_completed"]'::jsonb,NULL::jsonb),
(196,'["column","public","public_profiles","updated_at"]'::jsonb,NULL::jsonb),
(197,'["column","public","public_profiles","user_id"]'::jsonb,NULL::jsonb),
(198,'["column","public","ratings","comment"]'::jsonb,NULL::jsonb),
(199,'["column","public","ratings","created_at"]'::jsonb,NULL::jsonb),
(200,'["column","public","ratings","id"]'::jsonb,NULL::jsonb),
(201,'["column","public","ratings","match_id"]'::jsonb,NULL::jsonb),
(202,'["column","public","ratings","rated_id"]'::jsonb,NULL::jsonb),
(203,'["column","public","ratings","rater_id"]'::jsonb,NULL::jsonb),
(204,'["column","public","ratings","score"]'::jsonb,NULL::jsonb),
(205,'["column","public","reports","created_at"]'::jsonb,NULL::jsonb),
(206,'["column","public","reports","description"]'::jsonb,NULL::jsonb),
(207,'["column","public","reports","id"]'::jsonb,NULL::jsonb),
(208,'["column","public","reports","reason"]'::jsonb,NULL::jsonb),
(209,'["column","public","reports","reported_user_id"]'::jsonb,NULL::jsonb),
(210,'["column","public","reports","reporter_id"]'::jsonb,NULL::jsonb),
(211,'["column","public","reports","resolution_notes"]'::jsonb,NULL::jsonb),
(212,'["column","public","reports","resolved_at"]'::jsonb,NULL::jsonb),
(213,'["column","public","reports","status"]'::jsonb,NULL::jsonb),
(214,'["column","public","site_settings","key"]'::jsonb,NULL::jsonb),
(215,'["column","public","site_settings","updated_at"]'::jsonb,NULL::jsonb),
(216,'["column","public","site_settings","value"]'::jsonb,NULL::jsonb),
(217,'["column","public","swipes","created_at"]'::jsonb,NULL::jsonb),
(218,'["column","public","swipes","direction"]'::jsonb,NULL::jsonb),
(219,'["column","public","swipes","id"]'::jsonb,NULL::jsonb),
(220,'["column","public","swipes","item_id"]'::jsonb,NULL::jsonb),
(221,'["column","public","swipes","swiper_id"]'::jsonb,NULL::jsonb),
(222,'["column","public","system_incidents","created_at"]'::jsonb,NULL::jsonb),
(223,'["column","public","system_incidents","created_by"]'::jsonb,NULL::jsonb),
(224,'["column","public","system_incidents","id"]'::jsonb,NULL::jsonb),
(225,'["column","public","system_incidents","resolved_at"]'::jsonb,NULL::jsonb),
(226,'["column","public","system_incidents","severity"]'::jsonb,NULL::jsonb),
(227,'["column","public","system_incidents","status"]'::jsonb,NULL::jsonb),
(228,'["column","public","system_incidents","title"]'::jsonb,NULL::jsonb),
(229,'["column","public","system_incidents","updated_at"]'::jsonb,NULL::jsonb),
(230,'["column","public","uptime_checks","checked_at"]'::jsonb,NULL::jsonb),
(231,'["column","public","uptime_checks","component"]'::jsonb,NULL::jsonb),
(232,'["column","public","uptime_checks","id"]'::jsonb,NULL::jsonb),
(233,'["column","public","uptime_checks","latency_ms"]'::jsonb,NULL::jsonb),
(234,'["column","public","uptime_checks","status"]'::jsonb,NULL::jsonb),
(235,'["column","public","user_app_presence","active"]'::jsonb,NULL::jsonb),
(236,'["column","public","user_app_presence","last_seen"]'::jsonb,NULL::jsonb),
(237,'["column","public","user_app_presence","user_id"]'::jsonb,NULL::jsonb),
(238,'["column","public","user_categories","category"]'::jsonb,NULL::jsonb),
(239,'["column","public","user_categories","created_at"]'::jsonb,NULL::jsonb),
(240,'["column","public","user_categories","id"]'::jsonb,NULL::jsonb),
(241,'["column","public","user_categories","user_id"]'::jsonb,NULL::jsonb),
(242,'["column","public","user_roles","id"]'::jsonb,NULL::jsonb),
(243,'["column","public","user_roles","role"]'::jsonb,NULL::jsonb),
(244,'["column","public","user_roles","user_id"]'::jsonb,NULL::jsonb),
(245,'["column","public","user_suspensions","lifted_at"]'::jsonb,NULL::jsonb),
(246,'["column","public","user_suspensions","lifted_by"]'::jsonb,NULL::jsonb),
(247,'["column","public","user_suspensions","reason"]'::jsonb,NULL::jsonb),
(248,'["column","public","user_suspensions","suspended_at"]'::jsonb,NULL::jsonb),
(249,'["column","public","user_suspensions","suspended_by"]'::jsonb,NULL::jsonb),
(250,'["column","public","user_suspensions","user_id"]'::jsonb,NULL::jsonb),
(251,'["column","public","video_likes","created_at"]'::jsonb,NULL::jsonb),
(252,'["column","public","video_likes","id"]'::jsonb,NULL::jsonb),
(253,'["column","public","video_likes","user_id"]'::jsonb,NULL::jsonb),
(254,'["column","public","video_likes","video_id"]'::jsonb,NULL::jsonb),
(255,'["column","public","waitlist","converted_at"]'::jsonb,NULL::jsonb),
(256,'["column","public","waitlist","created_at"]'::jsonb,NULL::jsonb),
(257,'["column","public","waitlist","email"]'::jsonb,NULL::jsonb),
(258,'["column","public","waitlist","id"]'::jsonb,NULL::jsonb),
(259,'["column","public","waitlist","position"]'::jsonb,NULL::jsonb),
(260,'["column","public","waitlist","referral_code"]'::jsonb,NULL::jsonb),
(261,'["column","public","waitlist","referred_by"]'::jsonb,NULL::jsonb),
(262,'["function","public","accept_match",[["pg_catalog","uuid"]]]'::jsonb,'[["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(263,'["function","public","admin_set_user_suspension",[["pg_catalog","uuid"],["pg_catalog","text"],["pg_catalog","bool"]]]'::jsonb,'[["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(264,'["function","public","audit_staff_mutation",[]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(265,'["function","public","cancel_match",[["pg_catalog","uuid"]]]'::jsonb,'[["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(266,'["function","public","check_for_match",[]]'::jsonb,NULL::jsonb),
(267,'["function","public","check_trade_completion",[]]'::jsonb,NULL::jsonb),
(268,'["function","public","confirm_trade_delivery",[["pg_catalog","uuid"]]]'::jsonb,'[["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(269,'["function","public","create_conversation_on_accept",[]]'::jsonb,NULL::jsonb),
(270,'["function","public","create_proposal",[["pg_catalog","_uuid"],["pg_catalog","uuid"]]]'::jsonb,NULL::jsonb),
(271,'["function","public","create_proposal",[["pg_catalog","_uuid"],["pg_catalog","uuid"],["pg_catalog","int4"]]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(272,'["function","public","deactivate_items_on_trade_completion",[]]'::jsonb,NULL::jsonb),
(273,'["function","public","enforce_call_sessions_update_guard",[]]'::jsonb,NULL::jsonb),
(274,'["function","public","enforce_item_value_lock",[]]'::jsonb,NULL::jsonb),
(275,'["function","public","enforce_match_items_limit",[]]'::jsonb,NULL::jsonb),
(276,'["function","public","enforce_matches_update_guard",[]]'::jsonb,NULL::jsonb),
(277,'["function","public","enforce_messages_update_guard",[]]'::jsonb,NULL::jsonb),
(278,'["function","public","enforce_profiles_update_guard",[]]'::jsonb,NULL::jsonb),
(279,'["function","public","enforce_rating_integrity",[]]'::jsonb,NULL::jsonb),
(280,'["function","public","expire_ringing_calls",[]]'::jsonb,'[["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(281,'["function","public","get_my_matches",[]]'::jsonb,'[["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(282,'["function","public","get_user_ratings_with_items",[["pg_catalog","uuid"]]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(283,'["function","public","get_waitlist_position",[]]'::jsonb,NULL::jsonb),
(284,'["function","public","handle_new_user",[]]'::jsonb,NULL::jsonb),
(285,'["function","public","handle_trade_completion",[]]'::jsonb,NULL::jsonb),
(286,'["function","public","has_role",[["pg_catalog","uuid"],["public","app_role"]]]'::jsonb,NULL::jsonb),
(287,'["function","public","increment_video_view",[["pg_catalog","uuid"]]]'::jsonb,NULL::jsonb),
(288,'["function","public","is_conversation_blocked",[["pg_catalog","uuid"]]]'::jsonb,'[["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(289,'["function","public","is_conversation_participant",[["pg_catalog","uuid"]]]'::jsonb,NULL::jsonb),
(290,'["function","public","is_item_owner",[["pg_catalog","uuid"]]]'::jsonb,NULL::jsonb),
(291,'["function","public","is_match_participant",[["pg_catalog","uuid"]]]'::jsonb,NULL::jsonb),
(292,'["function","public","is_staff",[["pg_catalog","uuid"]]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(293,'["function","public","is_user_suspended",[["pg_catalog","uuid"]]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(294,'["function","public","mark_waitlist_conversion",[]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(295,'["function","public","nearby_items",[["pg_catalog","float8"],["pg_catalog","float8"],["pg_catalog","float8"],["pg_catalog","uuid"],["pg_catalog","int4"]]]'::jsonb,'[["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(296,'["function","public","notify_call_ended",[]]'::jsonb,NULL::jsonb),
(297,'["function","public","notify_on_match",[]]'::jsonb,NULL::jsonb),
(298,'["function","public","notify_on_trade_confirmed",[]]'::jsonb,NULL::jsonb),
(299,'["function","public","notify_push",[["pg_catalog","uuid"],["pg_catalog","text"],["pg_catalog","text"],["pg_catalog","jsonb"]]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(300,'["function","public","recommended_items",[["pg_catalog","uuid"],["pg_catalog","int4"]]]'::jsonb,'[["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(301,'["function","public","record_database_uptime_check",[]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(302,'["function","public","record_profile_signup_event",[]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(303,'["function","public","register_beta_tester",[["pg_catalog","text"],["pg_catalog","text"],["pg_catalog","text"],["pg_catalog","bool"]]]'::jsonb,'[["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(304,'["function","public","reject_match",[["pg_catalog","uuid"]]]'::jsonb,'[["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(305,'["function","public","reject_suspended_user_action",[]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(306,'["function","public","set_app_presence",[["pg_catalog","bool"]]]'::jsonb,'[["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(307,'["function","public","soft_delete_item",[["pg_catalog","uuid"]]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(308,'["function","public","soft_delete_message",[["pg_catalog","uuid"]]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(309,'["function","public","toggle_video_like",[["pg_catalog","uuid"]]]'::jsonb,NULL::jsonb),
(310,'["function","public","tr_push_call_ringing",[]]'::jsonb,NULL::jsonb),
(311,'["function","public","tr_push_match_accepted",[]]'::jsonb,NULL::jsonb),
(312,'["function","public","tr_push_missed_call",[]]'::jsonb,'[["PUBLIC","postgres","EXECUTE",false],["anon","postgres","EXECUTE",false],["authenticated","postgres","EXECUTE",false],["postgres","postgres","EXECUTE",false],["service_role","postgres","EXECUTE",false]]'::jsonb),
(313,'["function","public","tr_push_new_message",[]]'::jsonb,NULL::jsonb),
(314,'["function","public","tr_push_new_proposal",[]]'::jsonb,NULL::jsonb),
(315,'["function","public","update_updated_at_column",[]]'::jsonb,NULL::jsonb),
(316,'["sequence","public","observability_events_id_seq"]'::jsonb,'[["anon","postgres","SELECT",false],["anon","postgres","UPDATE",false],["anon","postgres","USAGE",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","UPDATE",false],["authenticated","postgres","USAGE",false],["postgres","postgres","SELECT",false],["postgres","postgres","UPDATE",false],["postgres","postgres","USAGE",false],["service_role","postgres","SELECT",false],["service_role","postgres","UPDATE",false],["service_role","postgres","USAGE",false]]'::jsonb),
(317,'["table","public","acquisition_attribution"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(318,'["table","public","admin_audit_logs"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(319,'["table","public","ai_validation_throttle"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(320,'["table","public","beta_testers"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(321,'["table","public","blocked_users"]'::jsonb,NULL::jsonb),
(322,'["table","public","call_sessions"]'::jsonb,NULL::jsonb),
(323,'["table","public","conversation_archives"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(324,'["table","public","conversation_hype_states"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(325,'["table","public","conversations"]'::jsonb,NULL::jsonb),
(326,'["table","public","device_tokens"]'::jsonb,NULL::jsonb),
(327,'["table","public","favorites"]'::jsonb,NULL::jsonb),
(328,'["table","public","incident_updates"]'::jsonb,NULL::jsonb),
(329,'["table","public","item_images"]'::jsonb,NULL::jsonb),
(330,'["table","public","item_videos"]'::jsonb,NULL::jsonb),
(331,'["table","public","items"]'::jsonb,NULL::jsonb),
(332,'["table","public","marketing_spend"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(333,'["table","public","match_items"]'::jsonb,NULL::jsonb),
(334,'["table","public","matches"]'::jsonb,NULL::jsonb),
(335,'["table","public","messages"]'::jsonb,NULL::jsonb),
(336,'["table","public","notifications"]'::jsonb,NULL::jsonb),
(337,'["table","public","nps_responses"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(338,'["table","public","observability_events"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(339,'["table","public","product_events"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(340,'["table","public","profiles"]'::jsonb,NULL::jsonb),
(341,'["table","public","ratings"]'::jsonb,NULL::jsonb),
(342,'["table","public","reports"]'::jsonb,NULL::jsonb),
(343,'["table","public","site_settings"]'::jsonb,NULL::jsonb),
(344,'["table","public","swipes"]'::jsonb,NULL::jsonb),
(345,'["table","public","system_incidents"]'::jsonb,NULL::jsonb),
(346,'["table","public","uptime_checks"]'::jsonb,NULL::jsonb),
(347,'["table","public","user_app_presence"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(348,'["table","public","user_categories"]'::jsonb,NULL::jsonb),
(349,'["table","public","user_roles"]'::jsonb,NULL::jsonb),
(350,'["table","public","user_suspensions"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb),
(351,'["table","public","video_likes"]'::jsonb,NULL::jsonb),
(352,'["table","public","waitlist"]'::jsonb,NULL::jsonb),
(353,'["view","public","public_profiles"]'::jsonb,'[["anon","postgres","DELETE",false],["anon","postgres","INSERT",false],["anon","postgres","MAINTAIN",false],["anon","postgres","REFERENCES",false],["anon","postgres","SELECT",false],["anon","postgres","TRIGGER",false],["anon","postgres","TRUNCATE",false],["anon","postgres","UPDATE",false],["authenticated","postgres","DELETE",false],["authenticated","postgres","INSERT",false],["authenticated","postgres","MAINTAIN",false],["authenticated","postgres","REFERENCES",false],["authenticated","postgres","SELECT",false],["authenticated","postgres","TRIGGER",false],["authenticated","postgres","TRUNCATE",false],["authenticated","postgres","UPDATE",false],["postgres","postgres","DELETE",false],["postgres","postgres","INSERT",false],["postgres","postgres","MAINTAIN",false],["postgres","postgres","REFERENCES",false],["postgres","postgres","SELECT",false],["postgres","postgres","TRIGGER",false],["postgres","postgres","TRUNCATE",false],["postgres","postgres","UPDATE",false],["service_role","postgres","DELETE",false],["service_role","postgres","INSERT",false],["service_role","postgres","MAINTAIN",false],["service_role","postgres","REFERENCES",false],["service_role","postgres","SELECT",false],["service_role","postgres","TRIGGER",false],["service_role","postgres","TRUNCATE",false],["service_role","postgres","UPDATE",false]]'::jsonb)
), rel AS (
 SELECT c.oid,c.relowner,c.relacl,c.relname::text name,c.relkind k
 FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid=c.relnamespace
 WHERE n.nspname='public' AND c.relkind IN ('r','v','S')
), objs(ident,acl,ownerid) AS (
 SELECT jsonb_build_array(CASE k WHEN 'r' THEN 'table' WHEN 'v' THEN 'view' ELSE 'sequence' END,'public',name),relacl,relowner FROM rel
 UNION ALL SELECT jsonb_build_array('column','public',r.name,a.attname::text),a.attacl,r.relowner
 FROM rel r JOIN pg_catalog.pg_attribute a ON a.attrelid=r.oid WHERE r.k IN ('r','v') AND a.attnum>0 AND NOT a.attisdropped
 UNION ALL SELECT jsonb_build_array('function','public',p.proname::text,coalesce((
 SELECT jsonb_agg(jsonb_build_array(tn.nspname::text,t.typname::text) ORDER BY a.pos)
 FROM unnest(p.proargtypes) WITH ORDINALITY AS a(typeoid,pos)
 JOIN pg_catalog.pg_type t ON t.oid=a.typeoid JOIN pg_catalog.pg_namespace tn ON tn.oid=t.typnamespace
 ),'[]'::jsonb)),p.proacl,p.proowner FROM pg_catalog.pg_proc p JOIN pg_catalog.pg_namespace n ON n.oid=p.pronamespace
 WHERE n.nspname='public' AND p.prokind='f'
), matched AS (
 SELECT w.i,w.expected,o.acl,o.ownerid,CASE WHEN o.acl IS NULL THEN 'N' WHEN cardinality(o.acl)=0 THEN 'E' ELSE 'G' END state
 FROM wanted w JOIN objs o ON o.ident=w.ident
), proof AS (
 SELECT *, CASE WHEN expected IS NULL THEN true ELSE state='G' AND
 (SELECT count(*) FROM aclexplode(CASE WHEN cardinality(acl)>0 THEN acl END))=jsonb_array_length(expected) AND
 NOT EXISTS (SELECT 1 FROM aclexplode(CASE WHEN cardinality(acl)>0 THEN acl END) x WHERE NOT (expected @> jsonb_build_array(jsonb_build_array(
 CASE WHEN x.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(x.grantee)::text END,pg_get_userbyid(x.grantor)::text,x.privilege_type,x.is_grantable))))
 AND (SELECT count(DISTINCT (x.grantee,x.grantor,x.privilege_type,x.is_grantable)) FROM aclexplode(CASE WHEN cardinality(acl)>0 THEN acl END) x)=jsonb_array_length(expected)
 END matches FROM matched
), def AS (
 SELECT CASE WHEN d.defaclnamespace=0 THEN 0 ELSE 1 END scope,d.defaclrole ownerid,
 array_position(ARRAY['r','S','f','T','n']::text[],d.defaclobjtype::text) typ,d.defaclacl acl
 FROM pg_default_acl d LEFT JOIN pg_namespace n ON n.oid=d.defaclnamespace WHERE d.defaclnamespace=0 OR n.nspname='public'
 ), all_acl AS (
 SELECT false def,i,0 scope,0 typ,ownerid,acl FROM matched UNION ALL SELECT true,NULL,scope,typ,ownerid,acl FROM def
 ), enc AS (
 SELECT a.*,array_position(ARRAY['PUBLIC','postgres','anon','authenticated','service_role','supabase_admin','supabase_auth_admin','supabase_storage_admin','authenticator','dashboard_user']::text[],pg_get_userbyid(a.ownerid)::text) own, v.c,v.entries,v.ok
 FROM all_acl a CROSS JOIN LATERAL (
 SELECT count(*) c,coalesce(jsonb_agg(jsonb_build_array(g,h,p,b) ORDER BY g,h,p,b),'[]'::jsonb) entries,
 coalesce(bool_and(g IS NOT NULL AND h IS NOT NULL AND p IS NOT NULL AND h<>1),true)
 AND count(*)=count(DISTINCT (g,h,p,b)) ok FROM (
 SELECT array_position(ARRAY['PUBLIC','postgres','anon','authenticated','service_role','supabase_admin','supabase_auth_admin','supabase_storage_admin','authenticator','dashboard_user']::text[],CASE WHEN x.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(x.grantee)::text END) g,
 array_position(ARRAY['PUBLIC','postgres','anon','authenticated','service_role','supabase_admin','supabase_auth_admin','supabase_storage_admin','authenticator','dashboard_user']::text[],pg_get_userbyid(x.grantor)::text) h,array_position(ARRAY['SELECT','INSERT','UPDATE','DELETE','TRUNCATE','REFERENCES','TRIGGER','MAINTAIN','USAGE','EXECUTE','CREATE','CONNECT','TEMPORARY']::text[],x.privilege_type) p,x.is_grantable b
 FROM aclexplode(CASE WHEN cardinality(a.acl)>0 AND cardinality(a.acl)<=64 THEN a.acl END) x) t
 ) v
 ), bucket AS (
 SELECT a.attnum pos,a.attisdropped gone,array_position(ARRAY['id','name','owner','created_at','updated_at','public','avif_autodetection','file_size_limit','allowed_mime_types','owner_id','type','versioning_status','lifecycle_configuration','lifecycle_configuration_generation']::text[],a.attname::text) col,
 format_type(a.atttypid,a.atttypmod) ft,a.attnotnull nn,a.attidentity ident,a.attgenerated gen,
 a.atthasdef hasdef,ad.oid IS NOT NULL actualdef,pg_get_expr(ad.adbin,ad.adrelid) expr
 FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace JOIN pg_attribute a ON a.attrelid=c.oid
 LEFT JOIN pg_attrdef ad ON ad.adrelid=c.oid AND ad.adnum=a.attnum
 WHERE n.nspname='storage' AND c.relname='buckets' AND c.relkind='r' AND a.attnum>0
 ), bc AS (
 SELECT *,CASE WHEN NOT actualdef THEN 0 WHEN expr='now()' THEN 1 WHEN expr='false' THEN 2
 WHEN expr='''STANDARD''::storage.buckettype' THEN 3 WHEN expr='''DISABLED''::text' THEN 4
 WHEN expr=('NULL::'||ft) THEN 5 ELSE -1 END d FROM bucket
 ), chk AS (
 SELECT (SELECT count(*)=354 AND count(DISTINCT i)=354 AND count(expected)=39 AND bool_and(matches) FROM proof)
 AND NOT EXISTS(SELECT FROM enc WHERE own IS NULL OR own=1 OR typ IS NULL OR NOT ok OR c>256 OR cardinality(acl)>64)
 AND (SELECT count(*)<=64 AND count(*)=count(DISTINCT(scope,ownerid,typ)) FROM def)
 AND (SELECT count(*) BETWEEN 14 AND 64 AND min(pos)=1 AND max(pos)=count(*) AND count(*) FILTER(WHERE NOT gone)=14
 AND count(DISTINCT col) FILTER(WHERE NOT gone)=14 AND bool_and(CASE WHEN gone THEN NOT actualdef AND NOT hasdef
 ELSE col IS NOT NULL AND ft=(ARRAY['text','text','uuid','timestamp with time zone','timestamp with time zone','boolean','boolean','bigint','text[]','text','storage.buckettype','text','jsonb','uuid']::text[])[col] AND nn=(col IN(1,2,11,12)) AND ident='' AND gen='' AND hasdef=actualdef
 AND CASE WHEN col IN(4,5) THEN d=1 WHEN col IN(6,7) THEN d=2 WHEN col IN(8,9,10) THEN d IN(0,5)
 WHEN col=11 THEN d=3 WHEN col=12 THEN d=4 ELSE d=0 END END) FROM bc)
 AND current_user='postgres' AND session_user='postgres' AND current_database()='postgres' AND inet_client_addr() IS NULL
 AND current_setting('transaction_read_only')='on' AND current_setting('server_version_num')='170012'
 AND current_schemas(false)=ARRAY['pg_catalog']::name[] ok
 ), records AS (
 SELECT def,i,scope,own,typ,jsonb_build_array(own,CASE WHEN acl IS NULL THEN 0 WHEN cardinality(acl)=0 THEN 1 ELSE 2 END,entries) rec FROM enc
 )
 SELECT CASE WHEN (SELECT ok FROM chk) THEN jsonb_build_array('OBS135-v1',
 (SELECT jsonb_agg(rec ORDER BY i) FROM records WHERE NOT def),
 (SELECT coalesce(jsonb_agg(jsonb_build_array(scope,typ,rec) ORDER BY scope,own,typ),'[]'::jsonb) FROM records WHERE def),
 (SELECT jsonb_agg(CASE WHEN gone THEN jsonb_build_array(pos,0,0) ELSE jsonb_build_array(pos,col,d) END ORDER BY pos) FROM bc))::text ELSE 'HOLD' END;
ROLLBACK;
OBS135_READONLY
)
[[ -n $j59_result && ${#j59_result} -le 524287 && $j59_result != *$'\n'* ]]
j59_storage_stock_fingerprint(){
  dbread "select md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname not in ('Participants can read private chat media','Participants can upload own private chat media','Owners can delete private chat media','Anyone can view item videos storage', 'Authenticated users can upload chat media', 'Authenticated users can upload item videos', 'Avatar images are publicly accessible', 'Item images are publicly accessible', 'Public can view chat media', 'Users can delete item images', 'Users can delete own avatar', 'Users can delete own chat media', 'Users can delete own item videos', 'Users can update item images', 'Users can update own avatar', 'Users can update own chat media', 'Users can update own item videos', 'Users can upload item images', 'Users can upload own avatar', 'Users can upload own chat media', 'Users can upload own item videos')"
}
j59_other_defaults(){
  dbread "select md5(coalesce(jsonb_agg(to_jsonb(a) order by a.oid)::text,'[]')) from pg_default_acl a where not (defaclrole='postgres'::regrole and defaclobjtype='f' and defaclnamespace='public'::regnamespace)"
}
stage=j59_pre_state
j59_other_defaults_before="$(j59_other_defaults)"
[[ $j59_other_defaults_before =~ ^[a-f0-9]{32}$ ]]
[[ ${j59_stock_exact:-false} = true && ${app_prefix_last_verified:-} = 135 ]]
[[ "$(printf '%s\n' "$j59_result" | sha256sum | cut -d' ' -f1)" = c2039f7b1879d8a05e076c35ae341f87ebba348ad16ef0617be4cae0b60f225b ]]
verify_prefix_pre 135
[[ "$(j59_storage_stock_fingerprint)" = "$app_storage_base_policy_before" ]]
stage=j59_control
j59_probe late
stage=j59_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j59_storage_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
peer_get empty
j59_scope_complete=true
stage=j60_controller
[[ "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next60" && -d "$GITHUB_WORKSPACE/next60" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" ]]
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next60" "$cid" "$w" <<'J60_PINNED' 3>>"$r/j60-fixed-trace" >/dev/null 2>&1
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={'.github/hypou-j59/array_deparse.py': 'bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47', '.github/hypou-j59/bucket_runtime.py': '7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438', '.github/hypou-j59/control.py': '2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573', '.github/hypou-j59/correlated_deparse.py': '00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f', '.github/hypou-j59/exact_deparse.py': '9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc', '.github/hypou-j59/j51_exact_deparse.py': '952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7', '.github/hypou-j59/j53_exact_deparse.py': '8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b', '.github/hypou-j59/j54_exact_deparse.py': 'eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22', '.github/hypou-j59/j55_exact_deparse.py': '67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a', '.github/hypou-j59/j56_exact_deparse.py': '6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58', '.github/hypou-j59/j58_exact_deparse.py': '98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8', '.github/hypou-j59/j59-metadata-draft.json': '19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a', '.github/hypou-j59/j59-observed-adapter.py': '493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7', '.github/hypou-j59/j59_exact_deparse.py': '97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a', '.github/hypou-j59/j60_batch.py': '2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba', '.github/hypou-j59/j60_catalog.py': 'f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b', '.github/hypou-j59/j60_control.py': 'c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58', '.github/hypou-j59/j60_pins.json': '611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5', '.github/hypou-j59/j60_shape.py': 'f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c', '.github/hypou-j59/launch.py': '8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b', '.github/hypou-j59/logical.py': '8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638', '.github/hypou-j59/physical.py': '3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232', '.github/hypou-j59/stock.py': '46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99', '.github/hypou-j59/stock_origin.sql': '6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363', 'supabase/migrations/20260905120000_security_hardening.sql': '67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809', 'supabase/migrations/20260905130000_fix_send_message_media_validation.sql': '33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60', 'supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql': '7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a', 'supabase/migrations/20260921120000_add_wishlist_items.sql': 'e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da', 'supabase/migrations/20260922120000_add_item_moderation.sql': '07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716', 'supabase/migrations/20260922150000_cash_only_proposals.sql': '22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47', 'supabase/migrations/20260925120000_keep_deleted_items_deleted.sql': '86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da', 'supabase/migrations/20260925130000_resolve_audit_findings.sql': '0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6', 'supabase/migrations/20260926140000_fix_media_validation_and_interests.sql': 'acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa'}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j60_catalog,j60_control
x=j60_control.run(root,sys.argv[2],Path(sys.argv[3]),j60_catalog)
ck(type(x) is tuple and x==tuple(range(138,145)) and all(type(i) is int for i in x))
J60_PINNED
stage=j60_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j59_storage_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
peer_get empty
j60_scope_complete=true
stage=j61_controller
[[ "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next61" && -d "$GITHUB_WORKSPACE/next61" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" ]]
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next61" "$cid" "$w" <<'J61_PINNED' 3>>"$r/j61-fixed-trace" >/dev/null 2>&1
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={'.github/hypou-j59/array_deparse.py': 'bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47', '.github/hypou-j59/bucket_runtime.py': '7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438', '.github/hypou-j59/control.py': '2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573', '.github/hypou-j59/correlated_deparse.py': '00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f', '.github/hypou-j59/exact_deparse.py': '9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc', '.github/hypou-j59/j51_exact_deparse.py': '952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7', '.github/hypou-j59/j53_exact_deparse.py': '8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b', '.github/hypou-j59/j54_exact_deparse.py': 'eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22', '.github/hypou-j59/j55_exact_deparse.py': '67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a', '.github/hypou-j59/j56_exact_deparse.py': '6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58', '.github/hypou-j59/j58_exact_deparse.py': '98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8', '.github/hypou-j59/j59-metadata-draft.json': '19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a', '.github/hypou-j59/j59-observed-adapter.py': '493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7', '.github/hypou-j59/j59_exact_deparse.py': '97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a', '.github/hypou-j59/j60_batch.py': '2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba', '.github/hypou-j59/j60_catalog.py': 'f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b', '.github/hypou-j59/j60_control.py': 'c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58', '.github/hypou-j59/j60_pins.json': '611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5', '.github/hypou-j59/j60_shape.py': 'f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c', '.github/hypou-j59/j61_batch.py': '0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988', '.github/hypou-j59/j61_catalog.py': 'b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712', '.github/hypou-j59/j61_control.py': '5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d', '.github/hypou-j59/j61_pins.json': 'd5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa', '.github/hypou-j59/j61_shape.py': '80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d', '.github/hypou-j59/launch.py': '8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b', '.github/hypou-j59/logical.py': '8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638', '.github/hypou-j59/physical.py': '3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232', '.github/hypou-j59/stock.py': '46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99', '.github/hypou-j59/stock_origin.sql': '6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363', 'supabase/migrations/20260905120000_security_hardening.sql': '67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809', 'supabase/migrations/20260905130000_fix_send_message_media_validation.sql': '33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60', 'supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql': '7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a', 'supabase/migrations/20260921120000_add_wishlist_items.sql': 'e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da', 'supabase/migrations/20260922120000_add_item_moderation.sql': '07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716', 'supabase/migrations/20260922150000_cash_only_proposals.sql': '22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47', 'supabase/migrations/20260925120000_keep_deleted_items_deleted.sql': '86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da', 'supabase/migrations/20260925130000_resolve_audit_findings.sql': '0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6', 'supabase/migrations/20260926140000_fix_media_validation_and_interests.sql': 'acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa', 'supabase/migrations/20260927120000_close_proposal_write_bypass.sql': '7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665', 'supabase/migrations/20260927121000_paginate_conversations.sql': '1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360', 'supabase/migrations/20260927122000_ai_consent.sql': '081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe', 'supabase/migrations/20260927123000_background_jobs.sql': 'beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac', 'supabase/migrations/20260927124000_scope_message_events.sql': '420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27', 'supabase/migrations/20260927125000_restore_staff_mfa.sql': '0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050', 'supabase/migrations/20260927125100_queue_wishlist.sql': 'd382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec'}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j61_catalog,j61_control
x=j61_control.run(root,sys.argv[2],Path(sys.argv[3]),j61_catalog)
ck(type(x) is tuple and x==tuple(range(145,152)) and all(type(i) is int for i in x))
J61_PINNED
stage=j61_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j59_storage_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
peer_get empty
j61_scope_complete=true
stage=j62_controller
[[ "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next62" && -d "$GITHUB_WORKSPACE/next62" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" ]]
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next62" "$cid" "$w" <<'J62_PINNED' 3>>"$r/j62-fixed-trace" >/dev/null 2>&1
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={'.github/hypou-j59/array_deparse.py': 'bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47', '.github/hypou-j59/bucket_runtime.py': '7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438', '.github/hypou-j59/control.py': '2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573', '.github/hypou-j59/correlated_deparse.py': '00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f', '.github/hypou-j59/exact_deparse.py': '9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc', '.github/hypou-j59/j51_exact_deparse.py': '952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7', '.github/hypou-j59/j53_exact_deparse.py': '8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b', '.github/hypou-j59/j54_exact_deparse.py': 'eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22', '.github/hypou-j59/j55_exact_deparse.py': '67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a', '.github/hypou-j59/j56_exact_deparse.py': '6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58', '.github/hypou-j59/j58_exact_deparse.py': '98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8', '.github/hypou-j59/j59-metadata-draft.json': '19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a', '.github/hypou-j59/j59-observed-adapter.py': '493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7', '.github/hypou-j59/j59_exact_deparse.py': '97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a', '.github/hypou-j59/j60_batch.py': '2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba', '.github/hypou-j59/j60_catalog.py': 'f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b', '.github/hypou-j59/j60_control.py': 'c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58', '.github/hypou-j59/j60_pins.json': '611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5', '.github/hypou-j59/j60_shape.py': 'f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c', '.github/hypou-j59/j61_batch.py': '0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988', '.github/hypou-j59/j61_catalog.py': 'b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712', '.github/hypou-j59/j61_control.py': '5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d', '.github/hypou-j59/j61_pins.json': 'd5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa', '.github/hypou-j59/j61_shape.py': '80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d', '.github/hypou-j59/launch.py': '8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b', '.github/hypou-j59/logical.py': '8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638', '.github/hypou-j59/physical.py': '3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232', '.github/hypou-j59/stock.py': '46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99', '.github/hypou-j59/stock_origin.sql': '6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363', 'supabase/migrations/20260905120000_security_hardening.sql': '67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809', 'supabase/migrations/20260905130000_fix_send_message_media_validation.sql': '33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60', 'supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql': '7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a', 'supabase/migrations/20260921120000_add_wishlist_items.sql': 'e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da', 'supabase/migrations/20260922120000_add_item_moderation.sql': '07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716', 'supabase/migrations/20260922150000_cash_only_proposals.sql': '22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47', 'supabase/migrations/20260925120000_keep_deleted_items_deleted.sql': '86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da', 'supabase/migrations/20260925130000_resolve_audit_findings.sql': '0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6', 'supabase/migrations/20260926140000_fix_media_validation_and_interests.sql': 'acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa', 'supabase/migrations/20260927120000_close_proposal_write_bypass.sql': '7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665', 'supabase/migrations/20260927121000_paginate_conversations.sql': '1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360', 'supabase/migrations/20260927122000_ai_consent.sql': '081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe', 'supabase/migrations/20260927123000_background_jobs.sql': 'beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac', 'supabase/migrations/20260927124000_scope_message_events.sql': '420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27', 'supabase/migrations/20260927125000_restore_staff_mfa.sql': '0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050', 'supabase/migrations/20260927125100_queue_wishlist.sql': 'd382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec', '.github/hypou-j59/j62_policy.py': 'ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93', '.github/hypou-j59/j62_rte_evolution.py': '22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f', '.github/hypou-j59/j62_control.py': '3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c', 'supabase/migrations/20260927125200_background_worker_schedule.sql': '20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b', 'supabase/migrations/20260927125300_rls_statement_identity.sql': '2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209'}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j62_control
x=j62_control.run(root,sys.argv[2],Path(sys.argv[3]))
ck(type(x) is tuple and x==(152,153) and all(type(i) is int for i in x))
J62_PINNED
stage=j62_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j59_storage_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
peer_get empty
j62_scope_complete=true
stage=j63_controller
[[ "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next63" && -d "$GITHUB_WORKSPACE/next63" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" ]]
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next63" "$cid" "$w" <<'J63_PINNED' 3>>"$r/j63-fixed-trace" >/dev/null 2>&1
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j63_control
x=j63_control.run(root,sys.argv[2],Path(sys.argv[3]))
ck(type(x) is tuple and x==(154,155) and all(type(i) is int for i in x))
J63_PINNED
stage=j63_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j59_storage_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
peer_get empty
j63_scope_complete=true
stage=j64_controller
[[ "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next64" && -d "$GITHUB_WORKSPACE/next64" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" ]]
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next64" "$cid" "$w" <<'J64_PINNED' 3>>"$r/j64-fixed-trace" >/dev/null 2>&1
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j64_control
x=j64_control.run(root,sys.argv[2],Path(sys.argv[3]))
ck(type(x) is tuple and x==(156,157) and all(type(i) is int for i in x))
J64_PINNED
stage=j64_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j59_storage_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
peer_get empty
j64_scope_complete=true
stage=j65_controller
[[ ${j64_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next65" && -d "$GITHUB_WORKSPACE/next65" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
j65_binding=$(env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next65" "$cid" "$w" "$app_storage_base_policy_before" <<'J65_PINNED' 3>>"$r/j65-fixed-trace" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j65_control
ck(len(sys.argv)==5 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
x=j65_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4])
ck(type(x)is tuple and len(x)==2 and type(x[0])is tuple and x[0]==(158,159,160) and all(type(i)is int for i in x[0]))
a=x[1];ck(type(a)is tuple and len(a)==2 and all(type(i)is int and 1<=i<=4294967295 for i in a) and a[0]!=a[1])
print("%d %d"%a)
J65_PINNED
)
[[ $j65_binding =~ ^([1-9][0-9]{0,9})\ ([1-9][0-9]{0,9})$ ]]
j65_upload_oid=${BASH_REMATCH[1]}; j65_update_oid=${BASH_REMATCH[2]}
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j65_upload_oid!=j65_update_oid))
unset j65_binding
j65_projected_stock_fingerprint(){
  [[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ ]] || return 1
  dbread "select case when (select count(*) from pg_policy p where p.polrelid='storage.objects'::regclass and ((p.polname='Suspended users cannot upload storage' AND p.oid=${j65_upload_oid}::oid) OR (p.polname='Suspended users cannot update storage' AND p.oid=${j65_update_oid}::oid)))=2 then (select md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname not in ('Participants can read private chat media','Participants can upload own private chat media','Owners can delete private chat media','Anyone can view item videos storage', 'Authenticated users can upload chat media', 'Authenticated users can upload item videos', 'Avatar images are publicly accessible', 'Item images are publicly accessible', 'Public can view chat media', 'Users can delete item images', 'Users can delete own avatar', 'Users can delete own chat media', 'Users can delete own item videos', 'Users can update item images', 'Users can update own avatar', 'Users can update own chat media', 'Users can update own item videos', 'Users can upload item images', 'Users can upload own avatar', 'Users can upload own chat media', 'Users can upload own item videos') and NOT ((p.polname='Suspended users cannot upload storage' AND p.oid=${j65_upload_oid}::oid) OR (p.polname='Suspended users cannot update storage' AND p.oid=${j65_update_oid}::oid))) else 'HOLD' end"
}
stage=j65_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j65_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
peer_get empty
j65_scope_complete=true
stage=j66_controller
[[ ${j65_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next66" && -d "$GITHUB_WORKSPACE/next66" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j65_upload_oid!=j65_update_oid))
j66_bucket_sha=$(env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next66" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" <<'J66_PINNED' 3>>"$r/j66-fixed-trace" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j66_control
ck(len(sys.argv)==7 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
pair=tuple(int(v)for v in sys.argv[5:7])
ck(len(pair)==2 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(pair,sys.argv[5:7])) and pair[0]!=pair[1])
x=j66_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair)
ck(type(x)is tuple and len(x)==3 and type(x[0])is tuple and x[0]==(161,162,163,164,165) and all(type(i)is int for i in x[0]))
ck(type(x[1])is tuple and x[1]==pair and all(type(i)is int for i in x[1]))
ck(type(x[2])is str and len(x[2])==64 and all(v in "0123456789abcdef" for v in x[2]))
print(x[2])
J66_PINNED
)
[[ $j66_bucket_sha =~ ^[0-9a-f]{64}$ ]]
stage=j66_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j65_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND EXISTS(SELECT 1 FROM storage.buckets WHERE id='chat-media' AND public IS FALSE) AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id='chat-media') AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media'))")" = "BUCKET:$j66_bucket_sha" ]]
peer_get empty
j66_scope_complete=true
stage=j67_controller
[[ ${j66_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next67" && -d "$GITHUB_WORKSPACE/next67" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j66_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j65_upload_oid!=j65_update_oid))
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next67" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j66_bucket_sha" <<'J67_PINNED' 3>>"$r/j67-fixed-trace" >/dev/null 2>&1
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j67_control
ck(len(sys.argv)==8 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
pair=tuple(int(v)for v in sys.argv[5:7])
ck(len(pair)==2 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(pair,sys.argv[5:7])) and pair[0]!=pair[1])
bucket=sys.argv[7];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
x=j67_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair,bucket)
ck(type(x)is tuple and len(x)==3 and type(x[0])is tuple and x[0]==(166,) and type(x[0][0])is int)
ck(type(x[1])is tuple and x[1]==pair and all(type(i)is int for i in x[1]))
ck(type(x[2])is str and x[2]==bucket)
J67_PINNED
stage=j67_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j65_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND EXISTS(SELECT 1 FROM storage.buckets WHERE id='chat-media' AND public IS FALSE) AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id='chat-media') AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media'))")" = "BUCKET:$j66_bucket_sha" ]]
peer_get empty
j67_scope_complete=true
stage=j68_controller
[[ ${j67_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next68" && -d "$GITHUB_WORKSPACE/next68" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j66_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j65_upload_oid!=j65_update_oid))
j68_binding=$(env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next68" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j66_bucket_sha" <<'J68_PINNED' 3>>"$r/j68-fixed-trace" 4>>"$r/j68-raw-context" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j68_control
ck(len(sys.argv)==8 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
pair=tuple(int(v)for v in sys.argv[5:7])
ck(len(pair)==2 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(pair,sys.argv[5:7])) and pair[0]!=pair[1])
bucket=sys.argv[7];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
x=j68_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair,bucket)
ck(type(x)is tuple and len(x)==4 and type(x[0])is tuple and x[0]==(167,) and type(x[0][0])is int)
ck(type(x[1])is tuple and x[1]==pair and all(type(i)is int for i in x[1]))
ck(type(x[2])is tuple and len(x[2])==2 and all(type(i)is int and 1<=i<=4294967295 for i in x[2]) and len(set(pair+x[2]))==4)
ck(type(x[3])is str and len(x[3])==64 and all(v in "0123456789abcdef" for v in x[3]) and x[3]!=bucket)
print("J68_BIND:"+str(x[2][0])+":"+str(x[2][1])+":"+x[3])
J68_PINNED
)
[[ $j68_binding =~ ^J68_BIND:([1-9][0-9]{0,9}):([1-9][0-9]{0,9}):([0-9a-f]{64})$ ]]
j68_read_oid=${BASH_REMATCH[1]}; j68_write_oid=${BASH_REMATCH[2]}; j68_bucket_sha=${BASH_REMATCH[3]}
((j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
[[ $j68_bucket_sha != "$j66_bucket_sha" ]]
unset j68_binding
j68_projected_stock_fingerprint(){
  [[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$  && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ ]] || return 1
  dbread "select case when (select count(*) from pg_policy p where p.polrelid='storage.objects'::regclass and ((p.polname='Suspended users cannot upload storage' AND p.oid=${j65_upload_oid}::oid) OR (p.polname='Suspended users cannot update storage' AND p.oid=${j65_update_oid}::oid) OR (p.polname='Authorized item media readers' AND p.oid=${j68_read_oid}::oid) OR (p.polname='Item uploads must belong to an existing owned item' AND p.oid=${j68_write_oid}::oid)))=4 then (select md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname not in ('Participants can read private chat media','Participants can upload own private chat media','Owners can delete private chat media','Anyone can view item videos storage', 'Authenticated users can upload chat media', 'Authenticated users can upload item videos', 'Avatar images are publicly accessible', 'Item images are publicly accessible', 'Public can view chat media', 'Users can delete item images', 'Users can delete own avatar', 'Users can delete own chat media', 'Users can delete own item videos', 'Users can update item images', 'Users can update own avatar', 'Users can update own chat media', 'Users can update own item videos', 'Users can upload item images', 'Users can upload own avatar', 'Users can upload own chat media', 'Users can upload own item videos') and NOT ((p.polname='Suspended users cannot upload storage' AND p.oid=${j65_upload_oid}::oid) OR (p.polname='Suspended users cannot update storage' AND p.oid=${j65_update_oid}::oid) OR (p.polname='Authorized item media readers' AND p.oid=${j68_read_oid}::oid) OR (p.polname='Item uploads must belong to an existing owned item' AND p.oid=${j68_write_oid}::oid))) else 'HOLD' end"
}
stage=j68_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j68_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
peer_get empty
j68_scope_complete=true
stage=j69_controller
[[ ${j68_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next69" && -d "$GITHUB_WORKSPACE/next69" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j68_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j65_upload_oid!=j65_update_oid && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next69" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j68_read_oid" "$j68_write_oid" "$j68_bucket_sha" <<'J69_PINNED' 3>>"$r/j69-fixed-trace" 4>>"$r/j69-raw-context" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8",".github/hypou-j59/j69_meta.py":"f9d1e3aa4181bb3d3022f9d6d127f4bf5bb511312123564d5217a914e2ecd626",".github/hypou-j59/j69_control.py":"95bcf70f3a3afaa1c27eee51d9fc0764f7d54c3a25f8c5973c1833ff9f8c709e","supabase/migrations/20261005121000_approximate_coordinates.sql":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","supabase/migrations/20261005122000_match_pagination.sql":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j69_control
ck(len(sys.argv)==10 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
ids=tuple(int(v)for v in sys.argv[5:9])
ck(len(ids)==4 and len(set(ids))==4 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(ids,sys.argv[5:9])))
pair=ids[:2];media=ids[2:]
bucket=sys.argv[9];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
x=j69_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair,media,bucket)
ck(type(x)is tuple and len(x)==4 and type(x[0])is tuple and x[0]==(168,169) and all(type(i)is int for i in x[0]))
ck(type(x[1])is tuple and x[1]==pair and all(type(i)is int for i in x[1]))
ck(type(x[2])is tuple and x[2]==media and all(type(i)is int for i in x[2]))
ck(type(x[3])is str and x[3]==bucket)
J69_PINNED
stage=j69_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j68_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
peer_get empty
j69_scope_complete=true
stage=j70_controller
[[ ${j69_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next70" && -d "$GITHUB_WORKSPACE/next70" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j68_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j65_upload_oid!=j65_update_oid && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next70" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j68_read_oid" "$j68_write_oid" "$j68_bucket_sha" <<'J70_PINNED' 3>>"$r/j70-fixed-trace" 4>>"$r/j70-raw-context" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8",".github/hypou-j59/j69_meta.py":"f9d1e3aa4181bb3d3022f9d6d127f4bf5bb511312123564d5217a914e2ecd626",".github/hypou-j59/j69_control.py":"95bcf70f3a3afaa1c27eee51d9fc0764f7d54c3a25f8c5973c1833ff9f8c709e","supabase/migrations/20261005121000_approximate_coordinates.sql":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","supabase/migrations/20261005122000_match_pagination.sql":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3",".github/hypou-j59/j69_acl.py":"faedb44a84e04782b1b1d0c48472ed8ce264690152d91e0b5cd8f77f04b4fbbb",".github/hypou-j59/j70_control.py":"c9bea296b29a331270c16f283af7c4681f9f2e15b1d1fbe30e80ca75205b7df8","supabase/migrations/20261006120000_security_remediation.sql":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j70_control
ck(len(sys.argv)==10 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
ids=tuple(int(v)for v in sys.argv[5:9])
ck(len(ids)==4 and len(set(ids))==4 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(ids,sys.argv[5:9])))
pair=ids[:2];media=ids[2:]
bucket=sys.argv[9];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
x=j70_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair,media,bucket)
ck(type(x)is tuple and len(x)==4 and type(x[0])is tuple and x[0]==(170,) and all(type(i)is int for i in x[0]))
ck(type(x[1])is tuple and x[1]==pair and all(type(i)is int for i in x[1]))
ck(type(x[2])is tuple and x[2]==media and all(type(i)is int for i in x[2]))
ck(type(x[3])is str and x[3]==bucket)
J70_PINNED
stage=j70_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j68_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
peer_get empty
j70_scope_complete=true
stage=j71_controller
[[ ${j70_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next71" && -d "$GITHUB_WORKSPACE/next71" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j68_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j65_upload_oid!=j65_update_oid && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next71" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j68_read_oid" "$j68_write_oid" "$j68_bucket_sha" <<'J71_PINNED' 3>>"$r/j71-fixed-trace" 4>>"$r/j71-raw-context" 5>>"$r/j71-target-context" 6>>"$r/j71-adaptive-context" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8",".github/hypou-j59/j69_meta.py":"f9d1e3aa4181bb3d3022f9d6d127f4bf5bb511312123564d5217a914e2ecd626",".github/hypou-j59/j69_control.py":"95bcf70f3a3afaa1c27eee51d9fc0764f7d54c3a25f8c5973c1833ff9f8c709e","supabase/migrations/20261005121000_approximate_coordinates.sql":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","supabase/migrations/20261005122000_match_pagination.sql":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3",".github/hypou-j59/j69_acl.py":"faedb44a84e04782b1b1d0c48472ed8ce264690152d91e0b5cd8f77f04b4fbbb",".github/hypou-j59/j70_control.py":"c9bea296b29a331270c16f283af7c4681f9f2e15b1d1fbe30e80ca75205b7df8","supabase/migrations/20261006120000_security_remediation.sql":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa",".github/hypou-j59/j71_inventory_meta.py":"4ca3e36f3c43042e48c44cd9b24e773042ad52af830b5a34fc72d4efa7452392",".github/hypou-j59/j71_routines.py":"ec0cd05fa3994b0d247904eb5a590a6c0e5c2f91aebdc24c39f8086338cdb6bd",".github/hypou-j59/j71_capture.py":"b8f104dd7a5ec526e28cf2ff2e88b29c82694e6482712fae957ee95341092092",".github/hypou-j59/j71_control.py":"cfe35d818c5ca2979529fa7fec3884d6e7335e1c3dcf4479e1c86a8beeeba377","supabase/migrations/20261019120000_item_inventory.sql":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j71_control
ck(len(sys.argv)==10 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
ids=tuple(int(v)for v in sys.argv[5:9])
ck(len(ids)==4 and len(set(ids))==4 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(ids,sys.argv[5:9])))
pair=ids[:2];media=ids[2:]
bucket=sys.argv[9];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
x=j71_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair,media,bucket)
ck(type(x)is tuple and len(x)==4 and type(x[0])is tuple and x[0]==(171,) and all(type(i)is int for i in x[0]))
ck(type(x[1])is tuple and x[1]==pair and all(type(i)is int for i in x[1]))
ck(type(x[2])is tuple and x[2]==media and all(type(i)is int for i in x[2]))
ck(type(x[3])is str and x[3]==bucket)
J71_PINNED
stage=j71_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j68_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
peer_get empty
j71_scope_complete=true
stage=j72_controller
[[ ${j71_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next72" && -d "$GITHUB_WORKSPACE/next72" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j68_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j65_upload_oid!=j65_update_oid && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
j72_binding=$(env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next72" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j68_read_oid" "$j68_write_oid" "$j68_bucket_sha" <<'J72_PINNED' 3>>"$r/j72-fixed-trace" 4>>"$r/j72-raw-context" 5>>"$r/j72-target-context" 6>>"$r/j72-adaptive-context" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8",".github/hypou-j59/j69_meta.py":"f9d1e3aa4181bb3d3022f9d6d127f4bf5bb511312123564d5217a914e2ecd626",".github/hypou-j59/j69_control.py":"95bcf70f3a3afaa1c27eee51d9fc0764f7d54c3a25f8c5973c1833ff9f8c709e","supabase/migrations/20261005121000_approximate_coordinates.sql":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","supabase/migrations/20261005122000_match_pagination.sql":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3",".github/hypou-j59/j69_acl.py":"faedb44a84e04782b1b1d0c48472ed8ce264690152d91e0b5cd8f77f04b4fbbb",".github/hypou-j59/j70_control.py":"c9bea296b29a331270c16f283af7c4681f9f2e15b1d1fbe30e80ca75205b7df8","supabase/migrations/20261006120000_security_remediation.sql":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa",".github/hypou-j59/j71_inventory_meta.py":"4ca3e36f3c43042e48c44cd9b24e773042ad52af830b5a34fc72d4efa7452392",".github/hypou-j59/j71_routines.py":"ec0cd05fa3994b0d247904eb5a590a6c0e5c2f91aebdc24c39f8086338cdb6bd",".github/hypou-j59/j71_capture.py":"b8f104dd7a5ec526e28cf2ff2e88b29c82694e6482712fae957ee95341092092",".github/hypou-j59/j71_control.py":"cfe35d818c5ca2979529fa7fec3884d6e7335e1c3dcf4479e1c86a8beeeba377","supabase/migrations/20261019120000_item_inventory.sql":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b",".github/hypou-j59/j72_capture.py":"6818cb846c64fa62145ebb6fad3dcd92fc1e9ca1640ade1a59e10a911c7e94ee",".github/hypou-j59/j72_meta.py":"05b217e416a660f03b7c6c2c748f290d8896c3cb82485396c8ad1d196862964c",".github/hypou-j59/j72_control.py":"2384b76135ec338dea4c7ea3fcec83d1a251b9430fc4f4f49d55afcd1bc8da47","supabase/migrations/20261021230000_deleted_chat_media_cleanup.sql":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","supabase/migrations/20261021233000_unreferenced_item_upload_cleanup.sql":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","supabase/migrations/20261022050000_release_deleted_trade_inventory.sql":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","supabase/migrations/20261022060000_unreferenced_video_upload_cleanup.sql":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j72_control
ck(len(sys.argv)==10 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
ids=tuple(int(v)for v in sys.argv[5:9])
ck(len(ids)==4 and len(set(ids))==4 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(ids,sys.argv[5:9])))
pair=ids[:2];media=ids[2:]
bucket=sys.argv[9];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
x=j72_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair,media,bucket)
ck(type(x)is tuple and len(x)==5 and type(x[0])is tuple and x[0]==(172,173,174,175) and all(type(i)is int for i in x[0]))
ck(type(x[1])is tuple and x[1]==pair and all(type(i)is int for i in x[1]))
ck(type(x[2])is tuple and x[2]==media and all(type(i)is int for i in x[2]))
cleanup=x[3];ck(type(cleanup)is tuple and len(cleanup)==2 and all(type(i)is int and 1<=i<=4294967295 for i in cleanup) and len(set(pair+media+cleanup))==6)
ck(type(x[4])is str and x[4]==bucket)
print('J72:%d:%d'%cleanup)
J72_PINNED
)
[[ $j72_binding =~ ^J72:([1-9][0-9]{0,9}):([1-9][0-9]{0,9})$ ]]
j72_image_oid=${BASH_REMATCH[1]}; j72_video_oid=${BASH_REMATCH[2]}
((j72_image_oid<=4294967295 && j72_video_oid<=4294967295 && j72_image_oid!=j72_video_oid && j72_image_oid!=j65_upload_oid && j72_image_oid!=j65_update_oid && j72_image_oid!=j68_read_oid && j72_image_oid!=j68_write_oid && j72_video_oid!=j65_upload_oid && j72_video_oid!=j65_update_oid && j72_video_oid!=j68_read_oid && j72_video_oid!=j68_write_oid))
unset j72_binding
j72_projected_stock_fingerprint(){
  [[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$  && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j72_image_oid =~ ^[1-9][0-9]{0,9}$ && $j72_video_oid =~ ^[1-9][0-9]{0,9}$ ]] || return 1
  dbread "select case when (select count(*) from pg_policy p where p.polrelid='storage.objects'::regclass and ((p.polname='Suspended users cannot upload storage' AND p.oid=${j65_upload_oid}::oid) OR (p.polname='Suspended users cannot update storage' AND p.oid=${j65_update_oid}::oid) OR (p.polname='Authorized item media readers' AND p.oid=${j68_read_oid}::oid) OR (p.polname='Item uploads must belong to an existing owned item' AND p.oid=${j68_write_oid}::oid) OR (p.polname='Owners can remove unreferenced item image uploads' AND p.oid=${j72_image_oid}::oid) OR (p.polname='Owners can remove unreferenced item video uploads' AND p.oid=${j72_video_oid}::oid)))=6 then (select md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname not in ('Participants can read private chat media','Participants can upload own private chat media','Owners can delete private chat media','Anyone can view item videos storage', 'Authenticated users can upload chat media', 'Authenticated users can upload item videos', 'Avatar images are publicly accessible', 'Item images are publicly accessible', 'Public can view chat media', 'Users can delete item images', 'Users can delete own avatar', 'Users can delete own chat media', 'Users can delete own item videos', 'Users can update item images', 'Users can update own avatar', 'Users can update own chat media', 'Users can update own item videos', 'Users can upload item images', 'Users can upload own avatar', 'Users can upload own chat media', 'Users can upload own item videos') and NOT ((p.polname='Suspended users cannot upload storage' AND p.oid=${j65_upload_oid}::oid) OR (p.polname='Suspended users cannot update storage' AND p.oid=${j65_update_oid}::oid) OR (p.polname='Authorized item media readers' AND p.oid=${j68_read_oid}::oid) OR (p.polname='Item uploads must belong to an existing owned item' AND p.oid=${j68_write_oid}::oid) OR (p.polname='Owners can remove unreferenced item image uploads' AND p.oid=${j72_image_oid}::oid) OR (p.polname='Owners can remove unreferenced item video uploads' AND p.oid=${j72_video_oid}::oid))) else 'HOLD' end"
}

stage=j72_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j72_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
peer_get empty
j72_scope_complete=true
stage=j73_controller
[[ ${j72_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next73" && -d "$GITHUB_WORKSPACE/next73" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j68_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j65_upload_oid!=j65_update_oid && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
[[ $j72_image_oid =~ ^[1-9][0-9]{0,9}$ && $j72_video_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j72_image_oid<=4294967295 && j72_video_oid<=4294967295 && j72_image_oid!=j72_video_oid && j72_image_oid!=j65_upload_oid && j72_image_oid!=j65_update_oid && j72_image_oid!=j68_read_oid && j72_image_oid!=j68_write_oid && j72_video_oid!=j65_upload_oid && j72_video_oid!=j65_update_oid && j72_video_oid!=j68_read_oid && j72_video_oid!=j68_write_oid))
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next73" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j68_read_oid" "$j68_write_oid" "$j72_image_oid" "$j72_video_oid" "$j68_bucket_sha" <<'J73_PINNED' 3>>"$r/j73-fixed-trace" 4>>"$r/j73-raw-context" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8",".github/hypou-j59/j69_meta.py":"f9d1e3aa4181bb3d3022f9d6d127f4bf5bb511312123564d5217a914e2ecd626",".github/hypou-j59/j69_control.py":"95bcf70f3a3afaa1c27eee51d9fc0764f7d54c3a25f8c5973c1833ff9f8c709e","supabase/migrations/20261005121000_approximate_coordinates.sql":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","supabase/migrations/20261005122000_match_pagination.sql":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3",".github/hypou-j59/j69_acl.py":"faedb44a84e04782b1b1d0c48472ed8ce264690152d91e0b5cd8f77f04b4fbbb",".github/hypou-j59/j70_control.py":"c9bea296b29a331270c16f283af7c4681f9f2e15b1d1fbe30e80ca75205b7df8","supabase/migrations/20261006120000_security_remediation.sql":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa",".github/hypou-j59/j71_inventory_meta.py":"4ca3e36f3c43042e48c44cd9b24e773042ad52af830b5a34fc72d4efa7452392",".github/hypou-j59/j71_routines.py":"ec0cd05fa3994b0d247904eb5a590a6c0e5c2f91aebdc24c39f8086338cdb6bd",".github/hypou-j59/j71_capture.py":"b8f104dd7a5ec526e28cf2ff2e88b29c82694e6482712fae957ee95341092092",".github/hypou-j59/j71_control.py":"cfe35d818c5ca2979529fa7fec3884d6e7335e1c3dcf4479e1c86a8beeeba377","supabase/migrations/20261019120000_item_inventory.sql":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b",".github/hypou-j59/j72_capture.py":"6818cb846c64fa62145ebb6fad3dcd92fc1e9ca1640ade1a59e10a911c7e94ee",".github/hypou-j59/j72_meta.py":"05b217e416a660f03b7c6c2c748f290d8896c3cb82485396c8ad1d196862964c",".github/hypou-j59/j72_control.py":"2384b76135ec338dea4c7ea3fcec83d1a251b9430fc4f4f49d55afcd1bc8da47","supabase/migrations/20261021230000_deleted_chat_media_cleanup.sql":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","supabase/migrations/20261021233000_unreferenced_item_upload_cleanup.sql":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","supabase/migrations/20261022050000_release_deleted_trade_inventory.sql":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","supabase/migrations/20261022060000_unreferenced_video_upload_cleanup.sql":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0",".github/hypou-j59/j73_capture.py":"b136563a5c74d47014c61f8ab63c1b44d80fc9bf6533c9785e30c1b322ec33a8",".github/hypou-j59/j73_meta.py":"9d6eb579a6faabe20c28bc2443cef0b4d323f8a5a40c13277d357d477cb2584f",".github/hypou-j59/j73_control.py":"5b3b5ca581f63632ec8b8028e1bd31c06b0c045695d439d28fdd88e32ccf6ce9","supabase/migrations/20261022080000_restrict_call_expiry_rpc.sql":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","supabase/migrations/20261022090000_restrict_public_status_helpers.sql":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","supabase/migrations/20261022100000_restrict_legacy_waitlist_position.sql":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","supabase/migrations/20261022110000_filter_hidden_items_from_public_ratings.sql":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","supabase/migrations/20261022120000_restrict_legacy_nearby_items_rpc.sql":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j73_control
ck(len(sys.argv)==12 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
ids=tuple(int(v)for v in sys.argv[5:11])
ck(len(ids)==6 and len(set(ids))==6 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(ids,sys.argv[5:11])))
pair=ids[:2];media=ids[2:4];cleanup=ids[4:]
bucket=sys.argv[11];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
x=j73_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair,media,cleanup,bucket)
ck(type(x)is tuple and len(x)==5 and type(x[0])is tuple and x[0]==(176,177,178,179,180) and all(type(i)is int for i in x[0]))
ck(type(x[1])is tuple and x[1]==pair and all(type(i)is int for i in x[1]))
ck(type(x[2])is tuple and x[2]==media and all(type(i)is int for i in x[2]))
ck(type(x[3])is tuple and x[3]==cleanup and all(type(i)is int for i in x[3]))
ck(type(x[4])is str and x[4]==bucket)
J73_PINNED
stage=j73_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j72_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
peer_get empty
j73_scope_complete=true
stage=j74_controller
[[ ${j73_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next74" && -d "$GITHUB_WORKSPACE/next74" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j68_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j65_upload_oid!=j65_update_oid && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
[[ $j72_image_oid =~ ^[1-9][0-9]{0,9}$ && $j72_video_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j72_image_oid<=4294967295 && j72_video_oid<=4294967295 && j72_image_oid!=j72_video_oid && j72_image_oid!=j65_upload_oid && j72_image_oid!=j65_update_oid && j72_image_oid!=j68_read_oid && j72_image_oid!=j68_write_oid && j72_video_oid!=j65_upload_oid && j72_video_oid!=j65_update_oid && j72_video_oid!=j68_read_oid && j72_video_oid!=j68_write_oid))
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next74" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j68_read_oid" "$j68_write_oid" "$j72_image_oid" "$j72_video_oid" "$j68_bucket_sha" <<'J74_PINNED' 3>>"$r/j74-fixed-trace" 4>>"$r/j74-raw-context" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j69_acl.py":"faedb44a84e04782b1b1d0c48472ed8ce264690152d91e0b5cd8f77f04b4fbbb",".github/hypou-j59/j69_control.py":"95bcf70f3a3afaa1c27eee51d9fc0764f7d54c3a25f8c5973c1833ff9f8c709e",".github/hypou-j59/j69_meta.py":"f9d1e3aa4181bb3d3022f9d6d127f4bf5bb511312123564d5217a914e2ecd626",".github/hypou-j59/j70_control.py":"c9bea296b29a331270c16f283af7c4681f9f2e15b1d1fbe30e80ca75205b7df8",".github/hypou-j59/j71_capture.py":"b8f104dd7a5ec526e28cf2ff2e88b29c82694e6482712fae957ee95341092092",".github/hypou-j59/j71_control.py":"cfe35d818c5ca2979529fa7fec3884d6e7335e1c3dcf4479e1c86a8beeeba377",".github/hypou-j59/j71_inventory_meta.py":"4ca3e36f3c43042e48c44cd9b24e773042ad52af830b5a34fc72d4efa7452392",".github/hypou-j59/j71_routines.py":"ec0cd05fa3994b0d247904eb5a590a6c0e5c2f91aebdc24c39f8086338cdb6bd",".github/hypou-j59/j72_capture.py":"6818cb846c64fa62145ebb6fad3dcd92fc1e9ca1640ade1a59e10a911c7e94ee",".github/hypou-j59/j72_control.py":"2384b76135ec338dea4c7ea3fcec83d1a251b9430fc4f4f49d55afcd1bc8da47",".github/hypou-j59/j72_meta.py":"05b217e416a660f03b7c6c2c748f290d8896c3cb82485396c8ad1d196862964c",".github/hypou-j59/j73_capture.py":"b136563a5c74d47014c61f8ab63c1b44d80fc9bf6533c9785e30c1b322ec33a8",".github/hypou-j59/j73_control.py":"5b3b5ca581f63632ec8b8028e1bd31c06b0c045695d439d28fdd88e32ccf6ce9",".github/hypou-j59/j73_meta.py":"9d6eb579a6faabe20c28bc2443cef0b4d323f8a5a40c13277d357d477cb2584f",".github/hypou-j59/j74_capture.py":"6ee0f3c36aa53b31a29c00d062efce16904a6febf332037fe0066531be7ac71b",".github/hypou-j59/j74_control.py":"75ced5c3ee64bc3d06b90161dce7ecc3b5c4717ee77d04480c77940d4d0b146f",".github/hypou-j59/j74_meta.py":"28ee6df999d62dfa95161e7af735a95f970dc46dc2bbd18fa2323cefcd3b3862",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","supabase/migrations/20261005121000_approximate_coordinates.sql":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","supabase/migrations/20261005122000_match_pagination.sql":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","supabase/migrations/20261006120000_security_remediation.sql":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","supabase/migrations/20261019120000_item_inventory.sql":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","supabase/migrations/20261021230000_deleted_chat_media_cleanup.sql":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","supabase/migrations/20261021233000_unreferenced_item_upload_cleanup.sql":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","supabase/migrations/20261022050000_release_deleted_trade_inventory.sql":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","supabase/migrations/20261022060000_unreferenced_video_upload_cleanup.sql":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","supabase/migrations/20261022080000_restrict_call_expiry_rpc.sql":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","supabase/migrations/20261022090000_restrict_public_status_helpers.sql":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","supabase/migrations/20261022100000_restrict_legacy_waitlist_position.sql":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","supabase/migrations/20261022110000_filter_hidden_items_from_public_ratings.sql":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","supabase/migrations/20261022120000_restrict_legacy_nearby_items_rpc.sql":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","supabase/migrations/20261022130000_scope_item_media_metadata_select.sql":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","supabase/migrations/20261022140000_serialize_video_like_toggles.sql":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","supabase/migrations/20261022150000_private_video_likes.sql":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","supabase/migrations/20261022160000_escape_wishlist_like_wildcards.sql":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","supabase/migrations/20261022170000_restrict_video_view_counter.sql":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","supabase/migrations/20261022180000_restrict_authenticated_rpc_surface.sql":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j74_control
ck(len(sys.argv)==12 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
ids=tuple(int(v)for v in sys.argv[5:11])
ck(len(ids)==6 and len(set(ids))==6 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(ids,sys.argv[5:11])))
pair=ids[:2];media=ids[2:4];cleanup=ids[4:]
bucket=sys.argv[11];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
x=j74_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair,media,cleanup,bucket)
ck(type(x)is tuple and len(x)==5 and type(x[0])is tuple and x[0]==(181,182,183,184,185,186) and all(type(i)is int for i in x[0]))
ck(type(x[1])is tuple and x[1]==pair and all(type(i)is int for i in x[1]))
ck(type(x[2])is tuple and x[2]==media and all(type(i)is int for i in x[2]))
ck(type(x[3])is tuple and x[3]==cleanup and all(type(i)is int for i in x[3]))
ck(type(x[4])is str and x[4]==bucket)
J74_PINNED
stage=j74_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j72_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
peer_get empty
j74_scope_complete=true
stage=j75_controller
[[ ${j74_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next75" && -d "$GITHUB_WORKSPACE/next75" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j68_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j65_upload_oid!=j65_update_oid && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
[[ $j72_image_oid =~ ^[1-9][0-9]{0,9}$ && $j72_video_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j72_image_oid<=4294967295 && j72_video_oid<=4294967295 && j72_image_oid!=j72_video_oid && j72_image_oid!=j65_upload_oid && j72_image_oid!=j65_update_oid && j72_image_oid!=j68_read_oid && j72_image_oid!=j68_write_oid && j72_video_oid!=j65_upload_oid && j72_video_oid!=j65_update_oid && j72_video_oid!=j68_read_oid && j72_video_oid!=j68_write_oid))
j75_binding=$(env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next75" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j68_read_oid" "$j68_write_oid" "$j72_image_oid" "$j72_video_oid" "$j68_bucket_sha" <<'J75_PINNED' 3>>"$r/j75-fixed-trace" 4>>"$r/j75-raw-context" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j69_acl.py":"faedb44a84e04782b1b1d0c48472ed8ce264690152d91e0b5cd8f77f04b4fbbb",".github/hypou-j59/j69_control.py":"95bcf70f3a3afaa1c27eee51d9fc0764f7d54c3a25f8c5973c1833ff9f8c709e",".github/hypou-j59/j69_meta.py":"f9d1e3aa4181bb3d3022f9d6d127f4bf5bb511312123564d5217a914e2ecd626",".github/hypou-j59/j70_control.py":"c9bea296b29a331270c16f283af7c4681f9f2e15b1d1fbe30e80ca75205b7df8",".github/hypou-j59/j71_capture.py":"b8f104dd7a5ec526e28cf2ff2e88b29c82694e6482712fae957ee95341092092",".github/hypou-j59/j71_control.py":"cfe35d818c5ca2979529fa7fec3884d6e7335e1c3dcf4479e1c86a8beeeba377",".github/hypou-j59/j71_inventory_meta.py":"4ca3e36f3c43042e48c44cd9b24e773042ad52af830b5a34fc72d4efa7452392",".github/hypou-j59/j71_routines.py":"ec0cd05fa3994b0d247904eb5a590a6c0e5c2f91aebdc24c39f8086338cdb6bd",".github/hypou-j59/j72_capture.py":"6818cb846c64fa62145ebb6fad3dcd92fc1e9ca1640ade1a59e10a911c7e94ee",".github/hypou-j59/j72_control.py":"2384b76135ec338dea4c7ea3fcec83d1a251b9430fc4f4f49d55afcd1bc8da47",".github/hypou-j59/j72_meta.py":"05b217e416a660f03b7c6c2c748f290d8896c3cb82485396c8ad1d196862964c",".github/hypou-j59/j73_capture.py":"b136563a5c74d47014c61f8ab63c1b44d80fc9bf6533c9785e30c1b322ec33a8",".github/hypou-j59/j73_control.py":"5b3b5ca581f63632ec8b8028e1bd31c06b0c045695d439d28fdd88e32ccf6ce9",".github/hypou-j59/j73_meta.py":"9d6eb579a6faabe20c28bc2443cef0b4d323f8a5a40c13277d357d477cb2584f",".github/hypou-j59/j74_capture.py":"6ee0f3c36aa53b31a29c00d062efce16904a6febf332037fe0066531be7ac71b",".github/hypou-j59/j74_control.py":"75ced5c3ee64bc3d06b90161dce7ecc3b5c4717ee77d04480c77940d4d0b146f",".github/hypou-j59/j74_meta.py":"28ee6df999d62dfa95161e7af735a95f970dc46dc2bbd18fa2323cefcd3b3862",".github/hypou-j59/j75_bucket.py":"0f83850c0789502b2cc48b3efb040f4f6f17561849409cc22df80c40f81da4db",".github/hypou-j59/j75_capture.py":"6c913cc3d38b55f5bb202cf305ad0d2b83b2dc5e36b68b58e9afd618ff4825b3",".github/hypou-j59/j75_control.py":"f56798cd9cfb0428f02302dc0c72fc4b61f4a207e962337531c7ab23a3abe53d",".github/hypou-j59/j75_inherited.py":"4d2122b2e13d4803dcf08b549440d2bdac596309041d52d80a702309fd061d36",".github/hypou-j59/j75_metadata.py":"614ef834b500a363820fd71dd893f088263c77f2c58f412335c8c6244245ce1e",".github/hypou-j59/j75_routines.py":"014c0c7c275c55cef50317e3bebb46c5bb046a6e8d879e9a0656ac59f1739636",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","supabase/migrations/20261005121000_approximate_coordinates.sql":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","supabase/migrations/20261005122000_match_pagination.sql":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","supabase/migrations/20261006120000_security_remediation.sql":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","supabase/migrations/20261019120000_item_inventory.sql":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","supabase/migrations/20261021230000_deleted_chat_media_cleanup.sql":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","supabase/migrations/20261021233000_unreferenced_item_upload_cleanup.sql":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","supabase/migrations/20261022050000_release_deleted_trade_inventory.sql":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","supabase/migrations/20261022060000_unreferenced_video_upload_cleanup.sql":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","supabase/migrations/20261022080000_restrict_call_expiry_rpc.sql":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","supabase/migrations/20261022090000_restrict_public_status_helpers.sql":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","supabase/migrations/20261022100000_restrict_legacy_waitlist_position.sql":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","supabase/migrations/20261022110000_filter_hidden_items_from_public_ratings.sql":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","supabase/migrations/20261022120000_restrict_legacy_nearby_items_rpc.sql":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","supabase/migrations/20261022130000_scope_item_media_metadata_select.sql":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","supabase/migrations/20261022140000_serialize_video_like_toggles.sql":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","supabase/migrations/20261022150000_private_video_likes.sql":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","supabase/migrations/20261022160000_escape_wishlist_like_wildcards.sql":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","supabase/migrations/20261022170000_restrict_video_view_counter.sql":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","supabase/migrations/20261022180000_restrict_authenticated_rpc_surface.sql":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","supabase/migrations/20261022190000_local_qa_business_guards.sql":"a19762e407a34699e6f6c4194312fc6d6a32975d1d80a0060ca78b1187af481c"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j75_control
ck(len(sys.argv)==12 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
ids=tuple(int(v)for v in sys.argv[5:11])
ck(len(ids)==6 and len(set(ids))==6 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(ids,sys.argv[5:11])))
pair=ids[:2];media=ids[2:4];cleanup=ids[4:]
bucket=sys.argv[11];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
x=j75_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair,media,cleanup,bucket)
ck(type(x)is tuple and len(x)==6 and type(x[0])is tuple and x[0]==(187,) and all(type(i)is int for i in x[0]))
ck(type(x[1])is tuple and x[1]==pair and all(type(i)is int for i in x[1]))
ck(type(x[2])is tuple and x[2]==media and all(type(i)is int for i in x[2]))
ck(type(x[3])is tuple and x[3]==cleanup and all(type(i)is int for i in x[3]))
avatar=x[4];ck(type(avatar)is tuple and len(avatar)==2 and all(type(i)is int and 1<=i<=4294967295 for i in avatar) and len(set(pair+media+cleanup+avatar))==8)
ck(type(x[5])is str and x[5]==bucket)
print('J75:%d:%d'%avatar)
J75_PINNED
)
[[ $j75_binding =~ ^J75:([1-9][0-9]{0,9}):([1-9][0-9]{0,9})$ ]]
j75_avatar_insert_oid=${BASH_REMATCH[1]}; j75_avatar_update_oid=${BASH_REMATCH[2]}
((j75_avatar_insert_oid<=4294967295 && j75_avatar_update_oid<=4294967295 && j75_avatar_insert_oid!=j75_avatar_update_oid && j75_avatar_insert_oid!=j65_upload_oid && j75_avatar_insert_oid!=j65_update_oid && j75_avatar_insert_oid!=j68_read_oid && j75_avatar_insert_oid!=j68_write_oid && j75_avatar_insert_oid!=j72_image_oid && j75_avatar_insert_oid!=j72_video_oid && j75_avatar_update_oid!=j65_upload_oid && j75_avatar_update_oid!=j65_update_oid && j75_avatar_update_oid!=j68_read_oid && j75_avatar_update_oid!=j68_write_oid && j75_avatar_update_oid!=j72_image_oid && j75_avatar_update_oid!=j72_video_oid))
unset j75_binding
j75_projected_stock_fingerprint(){
  [[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$  && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j72_image_oid =~ ^[1-9][0-9]{0,9}$ && $j72_video_oid =~ ^[1-9][0-9]{0,9}$ && $j75_avatar_insert_oid =~ ^[1-9][0-9]{0,9}$ && $j75_avatar_update_oid =~ ^[1-9][0-9]{0,9}$ ]] || return 1
  dbread "select case when (select count(*) from pg_policy p where p.polrelid='storage.objects'::regclass and ((p.polname='Suspended users cannot upload storage' AND p.oid=${j65_upload_oid}::oid) OR (p.polname='Suspended users cannot update storage' AND p.oid=${j65_update_oid}::oid) OR (p.polname='Authorized item media readers' AND p.oid=${j68_read_oid}::oid) OR (p.polname='Item uploads must belong to an existing owned item' AND p.oid=${j68_write_oid}::oid) OR (p.polname='Owners can remove unreferenced item image uploads' AND p.oid=${j72_image_oid}::oid) OR (p.polname='Owners can remove unreferenced item video uploads' AND p.oid=${j72_video_oid}::oid) OR (p.polname='Avatar writers must have an active identity' AND p.oid=${j75_avatar_insert_oid}::oid) OR (p.polname='Avatar updates require active identity' AND p.oid=${j75_avatar_update_oid}::oid)))=8 then (select md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname not in ('Participants can read private chat media','Participants can upload own private chat media','Owners can delete private chat media','Anyone can view item videos storage', 'Authenticated users can upload chat media', 'Authenticated users can upload item videos', 'Avatar images are publicly accessible', 'Item images are publicly accessible', 'Public can view chat media', 'Users can delete item images', 'Users can delete own avatar', 'Users can delete own chat media', 'Users can delete own item videos', 'Users can update item images', 'Users can update own avatar', 'Users can update own chat media', 'Users can update own item videos', 'Users can upload item images', 'Users can upload own avatar', 'Users can upload own chat media', 'Users can upload own item videos') and NOT ((p.polname='Suspended users cannot upload storage' AND p.oid=${j65_upload_oid}::oid) OR (p.polname='Suspended users cannot update storage' AND p.oid=${j65_update_oid}::oid) OR (p.polname='Authorized item media readers' AND p.oid=${j68_read_oid}::oid) OR (p.polname='Item uploads must belong to an existing owned item' AND p.oid=${j68_write_oid}::oid) OR (p.polname='Owners can remove unreferenced item image uploads' AND p.oid=${j72_image_oid}::oid) OR (p.polname='Owners can remove unreferenced item video uploads' AND p.oid=${j72_video_oid}::oid) OR (p.polname='Avatar writers must have an active identity' AND p.oid=${j75_avatar_insert_oid}::oid) OR (p.polname='Avatar updates require active identity' AND p.oid=${j75_avatar_update_oid}::oid))) else 'HOLD' end"
}
stage=j75_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j75_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
peer_get empty
j75_scope_complete=true
stage=j76_controller
[[ ${j75_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next76" && -d "$GITHUB_WORKSPACE/next76" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j68_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j65_upload_oid!=j65_update_oid && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
[[ $j72_image_oid =~ ^[1-9][0-9]{0,9}$ && $j72_video_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j72_image_oid<=4294967295 && j72_video_oid<=4294967295 && j72_image_oid!=j72_video_oid && j72_image_oid!=j65_upload_oid && j72_image_oid!=j65_update_oid && j72_image_oid!=j68_read_oid && j72_image_oid!=j68_write_oid && j72_video_oid!=j65_upload_oid && j72_video_oid!=j65_update_oid && j72_video_oid!=j68_read_oid && j72_video_oid!=j68_write_oid))
[[ $j75_avatar_insert_oid =~ ^[1-9][0-9]{0,9}$ && $j75_avatar_update_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j75_avatar_insert_oid<=4294967295 && j75_avatar_update_oid<=4294967295 && j75_avatar_insert_oid!=j75_avatar_update_oid && j75_avatar_insert_oid!=j65_upload_oid && j75_avatar_insert_oid!=j65_update_oid && j75_avatar_insert_oid!=j68_read_oid && j75_avatar_insert_oid!=j68_write_oid && j75_avatar_insert_oid!=j72_image_oid && j75_avatar_insert_oid!=j72_video_oid && j75_avatar_update_oid!=j65_upload_oid && j75_avatar_update_oid!=j65_update_oid && j75_avatar_update_oid!=j68_read_oid && j75_avatar_update_oid!=j68_write_oid && j75_avatar_update_oid!=j72_image_oid && j75_avatar_update_oid!=j72_video_oid))
env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next76" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j68_read_oid" "$j68_write_oid" "$j72_image_oid" "$j72_video_oid" "$j75_avatar_insert_oid" "$j75_avatar_update_oid" "$j68_bucket_sha" <<'J76_PINNED' 3>>"$r/j76-fixed-trace" 4>>"$r/j76-raw-context" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j69_acl.py":"faedb44a84e04782b1b1d0c48472ed8ce264690152d91e0b5cd8f77f04b4fbbb",".github/hypou-j59/j69_control.py":"95bcf70f3a3afaa1c27eee51d9fc0764f7d54c3a25f8c5973c1833ff9f8c709e",".github/hypou-j59/j69_meta.py":"f9d1e3aa4181bb3d3022f9d6d127f4bf5bb511312123564d5217a914e2ecd626",".github/hypou-j59/j70_control.py":"c9bea296b29a331270c16f283af7c4681f9f2e15b1d1fbe30e80ca75205b7df8",".github/hypou-j59/j71_capture.py":"b8f104dd7a5ec526e28cf2ff2e88b29c82694e6482712fae957ee95341092092",".github/hypou-j59/j71_control.py":"cfe35d818c5ca2979529fa7fec3884d6e7335e1c3dcf4479e1c86a8beeeba377",".github/hypou-j59/j71_inventory_meta.py":"4ca3e36f3c43042e48c44cd9b24e773042ad52af830b5a34fc72d4efa7452392",".github/hypou-j59/j71_routines.py":"ec0cd05fa3994b0d247904eb5a590a6c0e5c2f91aebdc24c39f8086338cdb6bd",".github/hypou-j59/j72_capture.py":"6818cb846c64fa62145ebb6fad3dcd92fc1e9ca1640ade1a59e10a911c7e94ee",".github/hypou-j59/j72_control.py":"2384b76135ec338dea4c7ea3fcec83d1a251b9430fc4f4f49d55afcd1bc8da47",".github/hypou-j59/j72_meta.py":"05b217e416a660f03b7c6c2c748f290d8896c3cb82485396c8ad1d196862964c",".github/hypou-j59/j73_capture.py":"b136563a5c74d47014c61f8ab63c1b44d80fc9bf6533c9785e30c1b322ec33a8",".github/hypou-j59/j73_control.py":"5b3b5ca581f63632ec8b8028e1bd31c06b0c045695d439d28fdd88e32ccf6ce9",".github/hypou-j59/j73_meta.py":"9d6eb579a6faabe20c28bc2443cef0b4d323f8a5a40c13277d357d477cb2584f",".github/hypou-j59/j74_capture.py":"6ee0f3c36aa53b31a29c00d062efce16904a6febf332037fe0066531be7ac71b",".github/hypou-j59/j74_control.py":"75ced5c3ee64bc3d06b90161dce7ecc3b5c4717ee77d04480c77940d4d0b146f",".github/hypou-j59/j74_meta.py":"28ee6df999d62dfa95161e7af735a95f970dc46dc2bbd18fa2323cefcd3b3862",".github/hypou-j59/j75_bucket.py":"0f83850c0789502b2cc48b3efb040f4f6f17561849409cc22df80c40f81da4db",".github/hypou-j59/j75_capture.py":"6c913cc3d38b55f5bb202cf305ad0d2b83b2dc5e36b68b58e9afd618ff4825b3",".github/hypou-j59/j75_control.py":"f56798cd9cfb0428f02302dc0c72fc4b61f4a207e962337531c7ab23a3abe53d",".github/hypou-j59/j75_inherited.py":"4d2122b2e13d4803dcf08b549440d2bdac596309041d52d80a702309fd061d36",".github/hypou-j59/j75_metadata.py":"614ef834b500a363820fd71dd893f088263c77f2c58f412335c8c6244245ce1e",".github/hypou-j59/j75_routines.py":"014c0c7c275c55cef50317e3bebb46c5bb046a6e8d879e9a0656ac59f1739636",".github/hypou-j59/j76_capture.py":"c1e2387cff00cf22a903f14dcf31334f48569e5246b27b66a193703021bb8fc5",".github/hypou-j59/j76_control.py":"91b7a97f89a017b0b40a24ff12bb0e6a608b94d5ca9bbc0d6ba9bdb8485a0a30",".github/hypou-j59/j76_inherited.py":"f3af59a658ba016a40ad941a0be24a9e0303cafe50568c02994d37bb3d0ed06f",".github/hypou-j59/j76_meta.py":"c9aa2afbef1e702492275828774df172f038b123e987a63f6d4dfe4c233a55d8",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","supabase/migrations/20261005121000_approximate_coordinates.sql":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","supabase/migrations/20261005122000_match_pagination.sql":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","supabase/migrations/20261006120000_security_remediation.sql":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","supabase/migrations/20261019120000_item_inventory.sql":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","supabase/migrations/20261021230000_deleted_chat_media_cleanup.sql":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","supabase/migrations/20261021233000_unreferenced_item_upload_cleanup.sql":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","supabase/migrations/20261022050000_release_deleted_trade_inventory.sql":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","supabase/migrations/20261022060000_unreferenced_video_upload_cleanup.sql":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","supabase/migrations/20261022080000_restrict_call_expiry_rpc.sql":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","supabase/migrations/20261022090000_restrict_public_status_helpers.sql":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","supabase/migrations/20261022100000_restrict_legacy_waitlist_position.sql":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","supabase/migrations/20261022110000_filter_hidden_items_from_public_ratings.sql":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","supabase/migrations/20261022120000_restrict_legacy_nearby_items_rpc.sql":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","supabase/migrations/20261022130000_scope_item_media_metadata_select.sql":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","supabase/migrations/20261022140000_serialize_video_like_toggles.sql":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","supabase/migrations/20261022150000_private_video_likes.sql":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","supabase/migrations/20261022160000_escape_wishlist_like_wildcards.sql":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","supabase/migrations/20261022170000_restrict_video_view_counter.sql":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","supabase/migrations/20261022180000_restrict_authenticated_rpc_surface.sql":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","supabase/migrations/20261022190000_local_qa_business_guards.sql":"a19762e407a34699e6f6c4194312fc6d6a32975d1d80a0060ca78b1187af481c","supabase/migrations/20261022200000_media_cleanup_and_push_eligibility.sql":"3961de64e2e9416132373c23cea6acd0cf4c4f17cabafee810125a5e48cd1b69"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j76_control
ck(len(sys.argv)==14 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
ids=tuple(int(v) for v in sys.argv[5:13])
ck(len(ids)==8 and len(set(ids))==8 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(ids,sys.argv[5:13])))
pair=ids[:2];media=ids[2:4];cleanup=ids[4:6];avatar=ids[6:]
bucket=sys.argv[13];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
x=j76_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair,media,cleanup,avatar,bucket)
ck(type(x)is tuple and len(x)==6 and type(x[0])is tuple and len(x[0])==1 and type(x[0][0])is int and x[0]==(188,))
for i,val in enumerate((pair,media,cleanup,avatar),1):ck(type(x[i])is tuple and len(x[i])==2 and all(type(q)is int for q in x[i]) and x[i]==val)
ck(type(x[5])is str and x[5]==bucket)
J76_PINNED
stage=j76_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j75_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
peer_get empty
j76_scope_complete=true
stage=j77_controller
[[ ${j76_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next79" && -d "$GITHUB_WORKSPACE/next79" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j68_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j65_upload_oid!=j65_update_oid && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
[[ $j72_image_oid =~ ^[1-9][0-9]{0,9}$ && $j72_video_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j72_image_oid<=4294967295 && j72_video_oid<=4294967295 && j72_image_oid!=j72_video_oid && j72_image_oid!=j65_upload_oid && j72_image_oid!=j65_update_oid && j72_image_oid!=j68_read_oid && j72_image_oid!=j68_write_oid && j72_video_oid!=j65_upload_oid && j72_video_oid!=j65_update_oid && j72_video_oid!=j68_read_oid && j72_video_oid!=j68_write_oid))
[[ $j75_avatar_insert_oid =~ ^[1-9][0-9]{0,9}$ && $j75_avatar_update_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j75_avatar_insert_oid<=4294967295 && j75_avatar_update_oid<=4294967295 && j75_avatar_insert_oid!=j75_avatar_update_oid && j75_avatar_insert_oid!=j65_upload_oid && j75_avatar_insert_oid!=j65_update_oid && j75_avatar_insert_oid!=j68_read_oid && j75_avatar_insert_oid!=j68_write_oid && j75_avatar_insert_oid!=j72_image_oid && j75_avatar_insert_oid!=j72_video_oid && j75_avatar_update_oid!=j65_upload_oid && j75_avatar_update_oid!=j65_update_oid && j75_avatar_update_oid!=j68_read_oid && j75_avatar_update_oid!=j68_write_oid && j75_avatar_update_oid!=j72_image_oid && j75_avatar_update_oid!=j72_video_oid))
j78_stamp_packet=$(env -i HYPOU_J77_VIEW_CATEGORY=1 PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next79" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j68_read_oid" "$j68_write_oid" "$j72_image_oid" "$j72_video_oid" "$j75_avatar_insert_oid" "$j75_avatar_update_oid" "$j68_bucket_sha" <<'J77_PINNED' 3>>"$r/j77-fixed-trace" 4>>"$r/j77-raw-context" 5>>"$r/j77-view-context" 6>>"$r/j78-fixed-trace" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j69_acl.py":"faedb44a84e04782b1b1d0c48472ed8ce264690152d91e0b5cd8f77f04b4fbbb",".github/hypou-j59/j69_control.py":"95bcf70f3a3afaa1c27eee51d9fc0764f7d54c3a25f8c5973c1833ff9f8c709e",".github/hypou-j59/j69_meta.py":"f9d1e3aa4181bb3d3022f9d6d127f4bf5bb511312123564d5217a914e2ecd626",".github/hypou-j59/j70_control.py":"c9bea296b29a331270c16f283af7c4681f9f2e15b1d1fbe30e80ca75205b7df8",".github/hypou-j59/j71_capture.py":"b8f104dd7a5ec526e28cf2ff2e88b29c82694e6482712fae957ee95341092092",".github/hypou-j59/j71_control.py":"cfe35d818c5ca2979529fa7fec3884d6e7335e1c3dcf4479e1c86a8beeeba377",".github/hypou-j59/j71_inventory_meta.py":"4ca3e36f3c43042e48c44cd9b24e773042ad52af830b5a34fc72d4efa7452392",".github/hypou-j59/j71_routines.py":"ec0cd05fa3994b0d247904eb5a590a6c0e5c2f91aebdc24c39f8086338cdb6bd",".github/hypou-j59/j72_capture.py":"6818cb846c64fa62145ebb6fad3dcd92fc1e9ca1640ade1a59e10a911c7e94ee",".github/hypou-j59/j72_control.py":"2384b76135ec338dea4c7ea3fcec83d1a251b9430fc4f4f49d55afcd1bc8da47",".github/hypou-j59/j72_meta.py":"05b217e416a660f03b7c6c2c748f290d8896c3cb82485396c8ad1d196862964c",".github/hypou-j59/j73_capture.py":"b136563a5c74d47014c61f8ab63c1b44d80fc9bf6533c9785e30c1b322ec33a8",".github/hypou-j59/j73_control.py":"5b3b5ca581f63632ec8b8028e1bd31c06b0c045695d439d28fdd88e32ccf6ce9",".github/hypou-j59/j73_meta.py":"9d6eb579a6faabe20c28bc2443cef0b4d323f8a5a40c13277d357d477cb2584f",".github/hypou-j59/j74_capture.py":"6ee0f3c36aa53b31a29c00d062efce16904a6febf332037fe0066531be7ac71b",".github/hypou-j59/j74_control.py":"75ced5c3ee64bc3d06b90161dce7ecc3b5c4717ee77d04480c77940d4d0b146f",".github/hypou-j59/j74_meta.py":"28ee6df999d62dfa95161e7af735a95f970dc46dc2bbd18fa2323cefcd3b3862",".github/hypou-j59/j75_bucket.py":"0f83850c0789502b2cc48b3efb040f4f6f17561849409cc22df80c40f81da4db",".github/hypou-j59/j75_capture.py":"6c913cc3d38b55f5bb202cf305ad0d2b83b2dc5e36b68b58e9afd618ff4825b3",".github/hypou-j59/j75_control.py":"f56798cd9cfb0428f02302dc0c72fc4b61f4a207e962337531c7ab23a3abe53d",".github/hypou-j59/j75_inherited.py":"4d2122b2e13d4803dcf08b549440d2bdac596309041d52d80a702309fd061d36",".github/hypou-j59/j75_metadata.py":"614ef834b500a363820fd71dd893f088263c77f2c58f412335c8c6244245ce1e",".github/hypou-j59/j75_routines.py":"014c0c7c275c55cef50317e3bebb46c5bb046a6e8d879e9a0656ac59f1739636",".github/hypou-j59/j76_capture.py":"c1e2387cff00cf22a903f14dcf31334f48569e5246b27b66a193703021bb8fc5",".github/hypou-j59/j76_control.py":"91b7a97f89a017b0b40a24ff12bb0e6a608b94d5ca9bbc0d6ba9bdb8485a0a30",".github/hypou-j59/j76_inherited.py":"f3af59a658ba016a40ad941a0be24a9e0303cafe50568c02994d37bb3d0ed06f",".github/hypou-j59/j76_meta.py":"c9aa2afbef1e702492275828774df172f038b123e987a63f6d4dfe4c233a55d8",".github/hypou-j59/j77_assembly_held.py":"f3572868623dc9c7b6b9af9d8ab8c08b705dcd1c0f1f9df14e8dacb45b7e69df",".github/hypou-j59/j77_catalog_projection_held.py":"183cf9788e8b6d2c51d6614c0d77b4ebcdd525a56d1c8abb3b3088908bbacd84",".github/hypou-j59/j77_control.py":"daaddc5ec668d74bdceabe0c43b040c85cc54baef0ed916e21949a5908e670a5",".github/hypou-j59/j77_deparse_held.py":"ad0e8fa183057b9fb964d43c278436d357fb8c61a947c0e41a0eff11570d806d",".github/hypou-j59/j77_dependencies_adapter_held.py":"f3c6729d58b22739207a0f0efe0bca4fdb036a75b4125b986cab7950b5b23dd1",".github/hypou-j59/j77_dependency_held.py":"8264a383d4b33ba75d5e58c1f6eab1a2175c42472b1388e059496d091166c1e4",".github/hypou-j59/j77_items_policy_held.py":"676414a77b9116278126a47be063681159031f0c78c9a45ca0f931e97e216d75",".github/hypou-j59/j77_legacy_invariant_held.py":"d8fb77f1878e5c7b8c6aad327e267a1c0aa04933b0b3346c9c8b575521174b8e",".github/hypou-j59/j77_new_capture_held.py":"8c0495d512e73790123d40ed5a902f00e2239754d726308347eaea7309d77169",".github/hypou-j59/j77_pg_metadata_held.py":"a84a308b461bd7af1e1d22c142831e9c1797545df532e054587dcf5ee79f13d8",".github/hypou-j59/j77_profile_view_held.py":"fb1c1c33920c16beac1a4013bfcf060012f81f56eee7364c3d54b02d88966c48",".github/hypou-j59/j77_source_held.py":"c7aa4f286c6d2b71dd84ba4cc248087bb50aa3db627793f5f15465cc26d2bc28",".github/hypou-j59/j77_typed_held.py":"e5846ea076a1bb7c3803a7812d78ebf77ed5a911afe7f4fc25d375ac969d5845",".github/hypou-j59/j78_200_201_held.py":"684175e6a27cb24d3f875107806c83c25aab4d1324551ebb6c05a991ae378877",".github/hypou-j59/j78_bridge_held.py":"51d46682dabbf29348a568b337d9bcf4d5796b1d07fb7df899bcbcff51a7c5c1",".github/hypou-j59/j78_capture_held.py":"a8e814c6950da46c22e386aebbecdab61d855a7bfbecf9d18bde6cc69516b0ec",".github/hypou-j59/j78_complement_held.py":"717bfe50d841a00982da880402edcc8ced52acf9c6adf9338f6ad32114707bea",".github/hypou-j59/j78_control.py":"b7bc657dcbec1eb24dd0fceacb155110a797bdc4909cc63660fc2149df2657b9",".github/hypou-j59/j78_handoff_digest_held.py":"536faf5c66170fb63ef281d938d8e54eac9df2c165ecee1e22be77084f1b7bd7",".github/hypou-j59/j78_predecessor_held.py":"63cced1595abf129a5a3757430be4e3baeb4552d1428315f56e2fe1bf7ffeea6",".github/hypou-j59/j79_avatar_routines_held.py":"f92e5fd6e30c753d8000a6070ff044f3b7c34bc4dee5367c0d81f93ae591b9b9",".github/hypou-j59/j79_avatar_tables_held.py":"f4201c7ec5989ef311a6293dea5d117a8962d869d46268724fbd2cc3a61c38c3",".github/hypou-j59/j79_avatar_trigger_policy_held.py":"7e1147d2c8e3e87a6fa71eb124b5be1e065f4616738877155a85fc7d9f26a755",".github/hypou-j59/j79_capture_held.py":"328d7caa0e96b9ca520a85e9f808de9c4571c22311e24c523a5032befc89b440",".github/hypou-j59/j79_complement_held.py":"d50895e793efdb86d365fe1ff492c844b0ccac68c658a9ea1ae3ff9608f59ff0",".github/hypou-j59/j79_control.py":"a0a228518ffe1cc0a2ba88ac1d9759c47c7aad2e59b055cc4bbc8f99af3f537d",".github/hypou-j59/j79_handoff201_held.py":"93bae8a7d2a6c690bc99826a113180e2730db7052308a27d08df1a536a99864f",".github/hypou-j59/j79_predecessor_held.py":"3e3f72bc88df3245c3c3cb21f5473bdd1bfde626fddffbb3113b95311db20e69",".github/hypou-j59/j79_source_held.py":"62109ea01ea6c23f10527153aab13bfa89cfbc178bef989f2f4c3cae08164f2c",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","supabase/migrations/20261005121000_approximate_coordinates.sql":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","supabase/migrations/20261005122000_match_pagination.sql":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","supabase/migrations/20261006120000_security_remediation.sql":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","supabase/migrations/20261019120000_item_inventory.sql":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","supabase/migrations/20261021230000_deleted_chat_media_cleanup.sql":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","supabase/migrations/20261021233000_unreferenced_item_upload_cleanup.sql":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","supabase/migrations/20261022050000_release_deleted_trade_inventory.sql":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","supabase/migrations/20261022060000_unreferenced_video_upload_cleanup.sql":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","supabase/migrations/20261022080000_restrict_call_expiry_rpc.sql":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","supabase/migrations/20261022090000_restrict_public_status_helpers.sql":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","supabase/migrations/20261022100000_restrict_legacy_waitlist_position.sql":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","supabase/migrations/20261022110000_filter_hidden_items_from_public_ratings.sql":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","supabase/migrations/20261022120000_restrict_legacy_nearby_items_rpc.sql":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","supabase/migrations/20261022130000_scope_item_media_metadata_select.sql":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","supabase/migrations/20261022140000_serialize_video_like_toggles.sql":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","supabase/migrations/20261022150000_private_video_likes.sql":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","supabase/migrations/20261022160000_escape_wishlist_like_wildcards.sql":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","supabase/migrations/20261022170000_restrict_video_view_counter.sql":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","supabase/migrations/20261022180000_restrict_authenticated_rpc_surface.sql":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","supabase/migrations/20261022190000_local_qa_business_guards.sql":"a19762e407a34699e6f6c4194312fc6d6a32975d1d80a0060ca78b1187af481c","supabase/migrations/20261022200000_media_cleanup_and_push_eligibility.sql":"3961de64e2e9416132373c23cea6acd0cf4c4f17cabafee810125a5e48cd1b69","supabase/migrations/20261022210000_qa_privacy_and_signup_limits.sql":"2757bcdb360a18b117de76e0e53c919b5d93331c5041f7800136fce6035e648a","supabase/migrations/20261022220000_profile_signup_default.sql":"46b68650f814a38e9563f9bd7f49c098d69b428bb29a8a69e93c19d7a638947b","supabase/migrations/20261022230000_proposal_retry_and_push_revalidation.sql":"cb1d7d5ba48fbe085f699d7aa87d9ce8ce4a4aa03b8b704e5c9eeafca96e7684","supabase/migrations/20261022233000_accepted_trade_media_guard.sql":"7d773ac97855d8934c56aa7c8737805c0827b75feacdf187df58a5b90c7ad3b9","supabase/migrations/20261022234000_profile_validator_permissions.sql":"19a243846372ab7c5d159f1c6135e18dfdd8d3464f77eb56ef7808e71cc83645","supabase/migrations/20261022235000_unicode_whitespace_validation.sql":"3263cafa35a0327c957ab8397c3ac23ac19d958f1551671e3bf65d98ece227b1","supabase/migrations/20261022235500_preserve_legacy_profile_updates.sql":"59ce0fe1611de838a3ce38a46be64d83d9b3a39f9a0b9fdc40033bf08c88422e","supabase/migrations/20261022235900_item_price_and_condition_bounds.sql":"c7cd1a361072a17f0ec76e25b4ea522d162e1b57f96c620c906c04f38f8024d8","supabase/migrations/20261023000000_bound_public_signup_quota.sql":"3db566b7f4a8d832671f9f577b732b7f004f88e059acd58cc633cc0bcc46b09f","supabase/migrations/20261023100000_public_profile_completed_trades.sql":"def3bd5903ffc249f7c68ac1da54676b74cfad50d4a8752adaff34381b191dd9","supabase/migrations/20261023103000_blocked_profile_directory_access.sql":"915dc5e9bd40efcf8f4fb6f21769e4563572464255452d93ca446e10145b9ce1","supabase/migrations/20261107214000_chat_text_send_idempotency.sql":"306b94715e90dca531f2234ec49cb9d6194fd9a14ffa1d108b36f4a6053d0f05","supabase/migrations/20261107221000_preserve_referenced_avatar_during_cleanup.sql":"64675701b777239f407b7cad5b48b7aa43f059d5850d7a47eadc509350f48954","supabase/migrations/20261107222000_queue_abandoned_avatar_cleanup.sql":"d8a7535a279fb67f62e3e9b0aa18f8816c73812b48463d11b3e78f8eaffe9126","supabase/migrations/20261107223000_serialize_avatar_cleanup_and_publication.sql":"8021b77c4baea6a39373a90988435fa21457084f121880fdc1b19082b4960977","supabase/migrations/20261107224000_retire_avatar_cleanup_paths.sql":"44e3a0764f06c214729cff13d103e818fc01f11270c38ca5405ff2b2a6c0a90c","supabase/migrations/20261107225000_limit_avatar_deletion_to_workers.sql":"4551728e0d6150da5d660ac6413e31c90836c2acb3ff3273fa92feb75303b505"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j78_predecessor_held as j77_control
import j78_handoff_digest_held as hd78
ck(len(sys.argv)==14 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
ids=tuple(int(v) for v in sys.argv[5:13])
ck(len(ids)==8 and len(set(ids))==8 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(ids,sys.argv[5:13])))
pair=ids[:2];media=ids[2:4];cleanup=ids[4:6];avatar=ids[6:]
bucket=sys.argv[13];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
x,seal=j77_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[4],pair,media,cleanup,avatar,bucket)
ck(type(x)is tuple and len(x)==6 and type(x[0])is tuple and len(x[0])==11 and all(type(i)is int for i in x[0]) and x[0]==tuple(range(189,200)))
for i,val in enumerate((pair,media,cleanup,avatar),1):ck(type(x[i])is tuple and len(x[i])==2 and all(type(q)is int for q in x[i]) and x[i]==val)
ck(type(x[5])is str and x[5]==bucket)
sys.stdout.write("S"+hd78.validate_hex(seal)+"!")
J77_PINNED
)
[[ $j78_stamp_packet =~ ^S[0-9a-f]{64}!$ ]]
j78_stamp=${j78_stamp_packet:1:64}
unset j78_stamp_packet
stage=j77_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j75_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
peer_get empty
j77_scope_complete=true
stage=j78_controller
[[ ${j77_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next79" && -d "$GITHUB_WORKSPACE/next79" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j68_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j65_upload_oid!=j65_update_oid && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
[[ $j72_image_oid =~ ^[1-9][0-9]{0,9}$ && $j72_video_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j72_image_oid<=4294967295 && j72_video_oid<=4294967295 && j72_image_oid!=j72_video_oid && j72_image_oid!=j65_upload_oid && j72_image_oid!=j65_update_oid && j72_image_oid!=j68_read_oid && j72_image_oid!=j68_write_oid && j72_video_oid!=j65_upload_oid && j72_video_oid!=j65_update_oid && j72_video_oid!=j68_read_oid && j72_video_oid!=j68_write_oid))
[[ $j75_avatar_insert_oid =~ ^[1-9][0-9]{0,9}$ && $j75_avatar_update_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j75_avatar_insert_oid<=4294967295 && j75_avatar_update_oid<=4294967295 && j75_avatar_insert_oid!=j75_avatar_update_oid && j75_avatar_insert_oid!=j65_upload_oid && j75_avatar_insert_oid!=j65_update_oid && j75_avatar_insert_oid!=j68_read_oid && j75_avatar_insert_oid!=j68_write_oid && j75_avatar_insert_oid!=j72_image_oid && j75_avatar_insert_oid!=j72_video_oid && j75_avatar_update_oid!=j65_upload_oid && j75_avatar_update_oid!=j65_update_oid && j75_avatar_update_oid!=j68_read_oid && j75_avatar_update_oid!=j68_write_oid && j75_avatar_update_oid!=j72_image_oid && j75_avatar_update_oid!=j72_video_oid))
j79_stamp_packet=$(env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next79" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j68_read_oid" "$j68_write_oid" "$j72_image_oid" "$j72_video_oid" "$j75_avatar_insert_oid" "$j75_avatar_update_oid" "$j68_bucket_sha" "$j78_stamp" <<'J78_PINNED' 6>>"$r/j78-fixed-trace" 7>>"$r/j79-fixed-trace" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j69_acl.py":"faedb44a84e04782b1b1d0c48472ed8ce264690152d91e0b5cd8f77f04b4fbbb",".github/hypou-j59/j69_control.py":"95bcf70f3a3afaa1c27eee51d9fc0764f7d54c3a25f8c5973c1833ff9f8c709e",".github/hypou-j59/j69_meta.py":"f9d1e3aa4181bb3d3022f9d6d127f4bf5bb511312123564d5217a914e2ecd626",".github/hypou-j59/j70_control.py":"c9bea296b29a331270c16f283af7c4681f9f2e15b1d1fbe30e80ca75205b7df8",".github/hypou-j59/j71_capture.py":"b8f104dd7a5ec526e28cf2ff2e88b29c82694e6482712fae957ee95341092092",".github/hypou-j59/j71_control.py":"cfe35d818c5ca2979529fa7fec3884d6e7335e1c3dcf4479e1c86a8beeeba377",".github/hypou-j59/j71_inventory_meta.py":"4ca3e36f3c43042e48c44cd9b24e773042ad52af830b5a34fc72d4efa7452392",".github/hypou-j59/j71_routines.py":"ec0cd05fa3994b0d247904eb5a590a6c0e5c2f91aebdc24c39f8086338cdb6bd",".github/hypou-j59/j72_capture.py":"6818cb846c64fa62145ebb6fad3dcd92fc1e9ca1640ade1a59e10a911c7e94ee",".github/hypou-j59/j72_control.py":"2384b76135ec338dea4c7ea3fcec83d1a251b9430fc4f4f49d55afcd1bc8da47",".github/hypou-j59/j72_meta.py":"05b217e416a660f03b7c6c2c748f290d8896c3cb82485396c8ad1d196862964c",".github/hypou-j59/j73_capture.py":"b136563a5c74d47014c61f8ab63c1b44d80fc9bf6533c9785e30c1b322ec33a8",".github/hypou-j59/j73_control.py":"5b3b5ca581f63632ec8b8028e1bd31c06b0c045695d439d28fdd88e32ccf6ce9",".github/hypou-j59/j73_meta.py":"9d6eb579a6faabe20c28bc2443cef0b4d323f8a5a40c13277d357d477cb2584f",".github/hypou-j59/j74_capture.py":"6ee0f3c36aa53b31a29c00d062efce16904a6febf332037fe0066531be7ac71b",".github/hypou-j59/j74_control.py":"75ced5c3ee64bc3d06b90161dce7ecc3b5c4717ee77d04480c77940d4d0b146f",".github/hypou-j59/j74_meta.py":"28ee6df999d62dfa95161e7af735a95f970dc46dc2bbd18fa2323cefcd3b3862",".github/hypou-j59/j75_bucket.py":"0f83850c0789502b2cc48b3efb040f4f6f17561849409cc22df80c40f81da4db",".github/hypou-j59/j75_capture.py":"6c913cc3d38b55f5bb202cf305ad0d2b83b2dc5e36b68b58e9afd618ff4825b3",".github/hypou-j59/j75_control.py":"f56798cd9cfb0428f02302dc0c72fc4b61f4a207e962337531c7ab23a3abe53d",".github/hypou-j59/j75_inherited.py":"4d2122b2e13d4803dcf08b549440d2bdac596309041d52d80a702309fd061d36",".github/hypou-j59/j75_metadata.py":"614ef834b500a363820fd71dd893f088263c77f2c58f412335c8c6244245ce1e",".github/hypou-j59/j75_routines.py":"014c0c7c275c55cef50317e3bebb46c5bb046a6e8d879e9a0656ac59f1739636",".github/hypou-j59/j76_capture.py":"c1e2387cff00cf22a903f14dcf31334f48569e5246b27b66a193703021bb8fc5",".github/hypou-j59/j76_control.py":"91b7a97f89a017b0b40a24ff12bb0e6a608b94d5ca9bbc0d6ba9bdb8485a0a30",".github/hypou-j59/j76_inherited.py":"f3af59a658ba016a40ad941a0be24a9e0303cafe50568c02994d37bb3d0ed06f",".github/hypou-j59/j76_meta.py":"c9aa2afbef1e702492275828774df172f038b123e987a63f6d4dfe4c233a55d8",".github/hypou-j59/j77_assembly_held.py":"f3572868623dc9c7b6b9af9d8ab8c08b705dcd1c0f1f9df14e8dacb45b7e69df",".github/hypou-j59/j77_catalog_projection_held.py":"183cf9788e8b6d2c51d6614c0d77b4ebcdd525a56d1c8abb3b3088908bbacd84",".github/hypou-j59/j77_control.py":"daaddc5ec668d74bdceabe0c43b040c85cc54baef0ed916e21949a5908e670a5",".github/hypou-j59/j77_deparse_held.py":"ad0e8fa183057b9fb964d43c278436d357fb8c61a947c0e41a0eff11570d806d",".github/hypou-j59/j77_dependencies_adapter_held.py":"f3c6729d58b22739207a0f0efe0bca4fdb036a75b4125b986cab7950b5b23dd1",".github/hypou-j59/j77_dependency_held.py":"8264a383d4b33ba75d5e58c1f6eab1a2175c42472b1388e059496d091166c1e4",".github/hypou-j59/j77_items_policy_held.py":"676414a77b9116278126a47be063681159031f0c78c9a45ca0f931e97e216d75",".github/hypou-j59/j77_legacy_invariant_held.py":"d8fb77f1878e5c7b8c6aad327e267a1c0aa04933b0b3346c9c8b575521174b8e",".github/hypou-j59/j77_new_capture_held.py":"8c0495d512e73790123d40ed5a902f00e2239754d726308347eaea7309d77169",".github/hypou-j59/j77_pg_metadata_held.py":"a84a308b461bd7af1e1d22c142831e9c1797545df532e054587dcf5ee79f13d8",".github/hypou-j59/j77_profile_view_held.py":"fb1c1c33920c16beac1a4013bfcf060012f81f56eee7364c3d54b02d88966c48",".github/hypou-j59/j77_source_held.py":"c7aa4f286c6d2b71dd84ba4cc248087bb50aa3db627793f5f15465cc26d2bc28",".github/hypou-j59/j77_typed_held.py":"e5846ea076a1bb7c3803a7812d78ebf77ed5a911afe7f4fc25d375ac969d5845",".github/hypou-j59/j78_200_201_held.py":"684175e6a27cb24d3f875107806c83c25aab4d1324551ebb6c05a991ae378877",".github/hypou-j59/j78_bridge_held.py":"51d46682dabbf29348a568b337d9bcf4d5796b1d07fb7df899bcbcff51a7c5c1",".github/hypou-j59/j78_capture_held.py":"a8e814c6950da46c22e386aebbecdab61d855a7bfbecf9d18bde6cc69516b0ec",".github/hypou-j59/j78_complement_held.py":"717bfe50d841a00982da880402edcc8ced52acf9c6adf9338f6ad32114707bea",".github/hypou-j59/j78_control.py":"b7bc657dcbec1eb24dd0fceacb155110a797bdc4909cc63660fc2149df2657b9",".github/hypou-j59/j78_handoff_digest_held.py":"536faf5c66170fb63ef281d938d8e54eac9df2c165ecee1e22be77084f1b7bd7",".github/hypou-j59/j78_predecessor_held.py":"63cced1595abf129a5a3757430be4e3baeb4552d1428315f56e2fe1bf7ffeea6",".github/hypou-j59/j79_avatar_routines_held.py":"f92e5fd6e30c753d8000a6070ff044f3b7c34bc4dee5367c0d81f93ae591b9b9",".github/hypou-j59/j79_avatar_tables_held.py":"f4201c7ec5989ef311a6293dea5d117a8962d869d46268724fbd2cc3a61c38c3",".github/hypou-j59/j79_avatar_trigger_policy_held.py":"7e1147d2c8e3e87a6fa71eb124b5be1e065f4616738877155a85fc7d9f26a755",".github/hypou-j59/j79_capture_held.py":"328d7caa0e96b9ca520a85e9f808de9c4571c22311e24c523a5032befc89b440",".github/hypou-j59/j79_complement_held.py":"d50895e793efdb86d365fe1ff492c844b0ccac68c658a9ea1ae3ff9608f59ff0",".github/hypou-j59/j79_control.py":"a0a228518ffe1cc0a2ba88ac1d9759c47c7aad2e59b055cc4bbc8f99af3f537d",".github/hypou-j59/j79_handoff201_held.py":"93bae8a7d2a6c690bc99826a113180e2730db7052308a27d08df1a536a99864f",".github/hypou-j59/j79_predecessor_held.py":"3e3f72bc88df3245c3c3cb21f5473bdd1bfde626fddffbb3113b95311db20e69",".github/hypou-j59/j79_source_held.py":"62109ea01ea6c23f10527153aab13bfa89cfbc178bef989f2f4c3cae08164f2c",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","supabase/migrations/20261005121000_approximate_coordinates.sql":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","supabase/migrations/20261005122000_match_pagination.sql":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","supabase/migrations/20261006120000_security_remediation.sql":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","supabase/migrations/20261019120000_item_inventory.sql":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","supabase/migrations/20261021230000_deleted_chat_media_cleanup.sql":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","supabase/migrations/20261021233000_unreferenced_item_upload_cleanup.sql":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","supabase/migrations/20261022050000_release_deleted_trade_inventory.sql":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","supabase/migrations/20261022060000_unreferenced_video_upload_cleanup.sql":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","supabase/migrations/20261022080000_restrict_call_expiry_rpc.sql":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","supabase/migrations/20261022090000_restrict_public_status_helpers.sql":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","supabase/migrations/20261022100000_restrict_legacy_waitlist_position.sql":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","supabase/migrations/20261022110000_filter_hidden_items_from_public_ratings.sql":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","supabase/migrations/20261022120000_restrict_legacy_nearby_items_rpc.sql":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","supabase/migrations/20261022130000_scope_item_media_metadata_select.sql":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","supabase/migrations/20261022140000_serialize_video_like_toggles.sql":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","supabase/migrations/20261022150000_private_video_likes.sql":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","supabase/migrations/20261022160000_escape_wishlist_like_wildcards.sql":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","supabase/migrations/20261022170000_restrict_video_view_counter.sql":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","supabase/migrations/20261022180000_restrict_authenticated_rpc_surface.sql":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","supabase/migrations/20261022190000_local_qa_business_guards.sql":"a19762e407a34699e6f6c4194312fc6d6a32975d1d80a0060ca78b1187af481c","supabase/migrations/20261022200000_media_cleanup_and_push_eligibility.sql":"3961de64e2e9416132373c23cea6acd0cf4c4f17cabafee810125a5e48cd1b69","supabase/migrations/20261022210000_qa_privacy_and_signup_limits.sql":"2757bcdb360a18b117de76e0e53c919b5d93331c5041f7800136fce6035e648a","supabase/migrations/20261022220000_profile_signup_default.sql":"46b68650f814a38e9563f9bd7f49c098d69b428bb29a8a69e93c19d7a638947b","supabase/migrations/20261022230000_proposal_retry_and_push_revalidation.sql":"cb1d7d5ba48fbe085f699d7aa87d9ce8ce4a4aa03b8b704e5c9eeafca96e7684","supabase/migrations/20261022233000_accepted_trade_media_guard.sql":"7d773ac97855d8934c56aa7c8737805c0827b75feacdf187df58a5b90c7ad3b9","supabase/migrations/20261022234000_profile_validator_permissions.sql":"19a243846372ab7c5d159f1c6135e18dfdd8d3464f77eb56ef7808e71cc83645","supabase/migrations/20261022235000_unicode_whitespace_validation.sql":"3263cafa35a0327c957ab8397c3ac23ac19d958f1551671e3bf65d98ece227b1","supabase/migrations/20261022235500_preserve_legacy_profile_updates.sql":"59ce0fe1611de838a3ce38a46be64d83d9b3a39f9a0b9fdc40033bf08c88422e","supabase/migrations/20261022235900_item_price_and_condition_bounds.sql":"c7cd1a361072a17f0ec76e25b4ea522d162e1b57f96c620c906c04f38f8024d8","supabase/migrations/20261023000000_bound_public_signup_quota.sql":"3db566b7f4a8d832671f9f577b732b7f004f88e059acd58cc633cc0bcc46b09f","supabase/migrations/20261023100000_public_profile_completed_trades.sql":"def3bd5903ffc249f7c68ac1da54676b74cfad50d4a8752adaff34381b191dd9","supabase/migrations/20261023103000_blocked_profile_directory_access.sql":"915dc5e9bd40efcf8f4fb6f21769e4563572464255452d93ca446e10145b9ce1","supabase/migrations/20261107214000_chat_text_send_idempotency.sql":"306b94715e90dca531f2234ec49cb9d6194fd9a14ffa1d108b36f4a6053d0f05","supabase/migrations/20261107221000_preserve_referenced_avatar_during_cleanup.sql":"64675701b777239f407b7cad5b48b7aa43f059d5850d7a47eadc509350f48954","supabase/migrations/20261107222000_queue_abandoned_avatar_cleanup.sql":"d8a7535a279fb67f62e3e9b0aa18f8816c73812b48463d11b3e78f8eaffe9126","supabase/migrations/20261107223000_serialize_avatar_cleanup_and_publication.sql":"8021b77c4baea6a39373a90988435fa21457084f121880fdc1b19082b4960977","supabase/migrations/20261107224000_retire_avatar_cleanup_paths.sql":"44e3a0764f06c214729cff13d103e818fc01f11270c38ca5405ff2b2a6c0a90c","supabase/migrations/20261107225000_limit_avatar_deletion_to_workers.sql":"4551728e0d6150da5d660ac6413e31c90836c2acb3ff3273fa92feb75303b505"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j79_predecessor_held
import j78_handoff_digest_held as h79_wire
ck(len(sys.argv)==15 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
ids=tuple(int(v) for v in sys.argv[5:13])
ck(len(ids)==8 and len(set(ids))==8 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(ids,sys.argv[5:13])))
pair=ids[:2];media=ids[2:4];cleanup=ids[4:6];avatar=ids[6:]
bucket=sys.argv[13];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
prior=("64e1ed537cee845e24bc82897717f209758b3bb1",53199174659,164742081269,18425524951,52813,"1cefeeaf9782ffc274165aaf23519a2b815a4ae12512d4625c3e4d9e37c7d7f0",18792,"63823ebd9e27e9f07a253b3dfbb9598dad15275cb3157c4c3fdf20a371c5bd01")
x,seal=j79_predecessor_held.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[14],prior,sys.argv[4],pair,media,cleanup,avatar,bucket)
ck(type(x)is tuple and len(x)==6 and type(x[0])is tuple and len(x[0])==2 and all(type(i)is int for i in x[0]) and x[0]==(200,201))
for i,val in enumerate((pair,media,cleanup,avatar),1):ck(type(x[i])is tuple and len(x[i])==2 and all(type(q)is int for q in x[i]) and x[i]==val)
ck(type(x[5])is str and x[5]==bucket)
sys.stdout.write("S"+h79_wire.validate_hex(seal)+"!")
J78_PINNED
)
[[ $j79_stamp_packet =~ ^S[0-9a-f]{64}!$ ]]
j79_stamp=${j79_stamp_packet:1:64}
unset j79_stamp_packet
unset j78_stamp
stage=j78_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j75_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
peer_get empty
j78_scope_complete=true
stage=j79_controller
[[ ${j78_scope_complete:-false} = true && "$(realpath -e -- "$GITHUB_WORKSPACE")/legacy" = "$PWD" && ! -L "$GITHUB_WORKSPACE/next79" && -d "$GITHUB_WORKSPACE/next79" ]]
[[ "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid")" = "$mark" && $app_storage_base_policy_before =~ ^[0-9a-f]{32}$ ]]
[[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$ && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j68_bucket_sha =~ ^[0-9a-f]{64}$ ]]
((j65_upload_oid<=4294967295 && j65_update_oid<=4294967295 && j68_read_oid<=4294967295 && j68_write_oid<=4294967295 && j65_upload_oid!=j65_update_oid && j68_read_oid!=j68_write_oid && j68_read_oid!=j65_upload_oid && j68_read_oid!=j65_update_oid && j68_write_oid!=j65_upload_oid && j68_write_oid!=j65_update_oid))
[[ $j72_image_oid =~ ^[1-9][0-9]{0,9}$ && $j72_video_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j72_image_oid<=4294967295 && j72_video_oid<=4294967295 && j72_image_oid!=j72_video_oid && j72_image_oid!=j65_upload_oid && j72_image_oid!=j65_update_oid && j72_image_oid!=j68_read_oid && j72_image_oid!=j68_write_oid && j72_video_oid!=j65_upload_oid && j72_video_oid!=j65_update_oid && j72_video_oid!=j68_read_oid && j72_video_oid!=j68_write_oid))
[[ $j75_avatar_insert_oid =~ ^[1-9][0-9]{0,9}$ && $j75_avatar_update_oid =~ ^[1-9][0-9]{0,9}$ ]]
((j75_avatar_insert_oid<=4294967295 && j75_avatar_update_oid<=4294967295 && j75_avatar_insert_oid!=j75_avatar_update_oid && j75_avatar_insert_oid!=j65_upload_oid && j75_avatar_insert_oid!=j65_update_oid && j75_avatar_insert_oid!=j68_read_oid && j75_avatar_insert_oid!=j68_write_oid && j75_avatar_insert_oid!=j72_image_oid && j75_avatar_insert_oid!=j72_video_oid && j75_avatar_update_oid!=j65_upload_oid && j75_avatar_update_oid!=j65_update_oid && j75_avatar_update_oid!=j68_read_oid && j75_avatar_update_oid!=j68_write_oid && j75_avatar_update_oid!=j72_image_oid && j75_avatar_update_oid!=j72_video_oid))
j79_policy_packet=$(env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" python3 -I -B - "$GITHUB_WORKSPACE/next79" "$cid" "$w" "$app_storage_base_policy_before" "$j65_upload_oid" "$j65_update_oid" "$j68_read_oid" "$j68_write_oid" "$j72_image_oid" "$j72_video_oid" "$j75_avatar_insert_oid" "$j75_avatar_update_oid" "$j68_bucket_sha" "$j79_stamp" <<'J79_PINNED' 7>>"$r/j79-fixed-trace" 2>/dev/null
import hashlib,os,sys,stat
from pathlib import Path
root=Path(sys.argv[1]);pins={".github/hypou-j59/array_deparse.py":"bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47",".github/hypou-j59/bucket_runtime.py":"7f9538ce022368b11be820ba6625d0af24594ea60beb96c48465235ead7f7438",".github/hypou-j59/control.py":"2a23fbf868d74c9dcba74e998c07bf13b40cebc0e291512525b914fa569a9573",".github/hypou-j59/correlated_deparse.py":"00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f",".github/hypou-j59/exact_deparse.py":"9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc",".github/hypou-j59/j51_exact_deparse.py":"952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7",".github/hypou-j59/j53_exact_deparse.py":"8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b",".github/hypou-j59/j54_exact_deparse.py":"eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22",".github/hypou-j59/j55_exact_deparse.py":"67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a",".github/hypou-j59/j56_exact_deparse.py":"6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58",".github/hypou-j59/j58_exact_deparse.py":"98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8",".github/hypou-j59/j59-metadata-draft.json":"19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a",".github/hypou-j59/j59-observed-adapter.py":"493ab3026f2f8f94011d992f48b23fc3bcf3234bcb9caa16383cdabb08af7fd7",".github/hypou-j59/j59_exact_deparse.py":"97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a",".github/hypou-j59/j60_batch.py":"2b27e5c7d1524ccb12482300576c023f5d7efcf034633f1818fee5cdd009a1ba",".github/hypou-j59/j60_catalog.py":"f15c85d2356bcb4c1887ba053cf7a87f07de2665d07be1a6d27f66cc3a0cfb4b",".github/hypou-j59/j60_control.py":"c17416197c2e6a6ebc26e3e28361c50c04e6bb39919fa2b4277a5371cb093a58",".github/hypou-j59/j60_pins.json":"611051d19bba2d507d47600d40c858be9eeec36b6b9e75dafcf7e7111a8be6b5",".github/hypou-j59/j60_shape.py":"f7bad4c65e64194344eddb589ee3748e7483081e9fbf4d2b803c10f7ddba4a5c",".github/hypou-j59/j61_batch.py":"0185eb64838f0d2f31d36d9251a1b323352f760e4cf8de8531f4ebb9b1860988",".github/hypou-j59/j61_catalog.py":"b5f7fd74c46b24a5bacd05f71815eefe8cd1fc1378eba7abb6a72b9b79d69712",".github/hypou-j59/j61_control.py":"5c3ac121eded9bc9c9b110652334b148b6004c2e99f0fb7197fe3fd7f9aa376d",".github/hypou-j59/j61_pins.json":"d5995f20f718f990a9c98b35c38feb68b866c872a5c59f6dc772bd86994146aa",".github/hypou-j59/j61_shape.py":"80f2289424dedfc6a4fa40ac2b7b0de581deed5d68818f22c73a3e581065e56d",".github/hypou-j59/j62_control.py":"3513de7bbc48c4cd903988271e4a38c6dda6f9ebfd1240fa8a4b7d122e23f40c",".github/hypou-j59/j62_policy.py":"ffa8a16476d94ab6ffc32714d4129dd59028c390545c9ee17aee280abc93ef93",".github/hypou-j59/j62_rte_evolution.py":"22ab1a5d9d75ecda448fa732d3411b3ac5950320dc09acc504f93db9cc64a55f",".github/hypou-j59/j63_control.py":"2af51515b689fb26b1be7ee925eae786351a6efefb59aead26fa950560283e60",".github/hypou-j59/j63_meta.py":"2dc183d251e0bdc7653d0305818de7532329c6ff7275baf15b66070077847d0d",".github/hypou-j59/j64_control.py":"3dbbc268e3f9e5289bd685ecc2e36070d1eb8042d32f6152b0d3a87c30e23393",".github/hypou-j59/j64_ext.py":"a97650e61ff035656e60499a8568f394a73e5fd0ae05a3b12aada98afcb69ecf",".github/hypou-j59/j64_meta.py":"db1c74a949960cdf2a585d32ffc91282f1fd1607e56a740c54d2d6c51202a88a",".github/hypou-j59/j65_capture.py":"e0a3203ba0b068369fd2aac07d154f0bdd59474ff266e1701da320864d6e7086",".github/hypou-j59/j65_control.py":"3c8df0a30b4d33b046b84d1c3c72c3a3d79001785d1a7f56956216ed48f244bc",".github/hypou-j59/j65_meta.py":"6dc6cb0eab9b51e89386105ec5a0fa93fbffdb41d3ade6f2cc4a6def9ae5e8f5",".github/hypou-j59/j65_receipts.py":"6741b90fda32cc9c90ca3be417ed0ae9f20dba28ad55435ac93e55daace87ee9",".github/hypou-j59/j66_capture.py":"28772b53faace2aa967f29243aea7fafd510ed9b11dbdff0243cc22d3e8bedb6",".github/hypou-j59/j66_control.py":"0787cea0a40da4b8ac6bcbfb2af4feeb8bad4c763c871b4fdd00474879269ef9",".github/hypou-j59/j66_meta.py":"ac9e19419e0ebb963a54f472880714ec695a40ac6d13fae5af50e5bca28b20ae",".github/hypou-j59/j66_receipts.py":"9110ac55ecb27ba639d63d8b239d2cab1b936c9743cda57d3d4bf38d7a67f146",".github/hypou-j59/j67_control.py":"8f10d2368c71f475176d02790294f3c509a776fc3d02685ac17cc0a2b0361067",".github/hypou-j59/j68_control.py":"9c04a0bdc2f40753722fe5f7c8f347a6a48000a6e1e8877b5db910d28a44c80b",".github/hypou-j59/j68_meta.py":"ea4c4deb7c20cc9df62014cac9e9473c2ab2a3a82b525a6f53f899f34945e2e1",".github/hypou-j59/j68_predicates.py":"1be0d8d4e19a3fa5c9eb4c080e5cfeaed0183bc06606fdda49ec3013ea4c8003",".github/hypou-j59/j68_raw.py":"9f1d24e96b547182c98c6b1d7f28c54edf0eb90e99a71d72715d961fb710db07",".github/hypou-j59/j69_acl.py":"faedb44a84e04782b1b1d0c48472ed8ce264690152d91e0b5cd8f77f04b4fbbb",".github/hypou-j59/j69_control.py":"95bcf70f3a3afaa1c27eee51d9fc0764f7d54c3a25f8c5973c1833ff9f8c709e",".github/hypou-j59/j69_meta.py":"f9d1e3aa4181bb3d3022f9d6d127f4bf5bb511312123564d5217a914e2ecd626",".github/hypou-j59/j70_control.py":"c9bea296b29a331270c16f283af7c4681f9f2e15b1d1fbe30e80ca75205b7df8",".github/hypou-j59/j71_capture.py":"b8f104dd7a5ec526e28cf2ff2e88b29c82694e6482712fae957ee95341092092",".github/hypou-j59/j71_control.py":"cfe35d818c5ca2979529fa7fec3884d6e7335e1c3dcf4479e1c86a8beeeba377",".github/hypou-j59/j71_inventory_meta.py":"4ca3e36f3c43042e48c44cd9b24e773042ad52af830b5a34fc72d4efa7452392",".github/hypou-j59/j71_routines.py":"ec0cd05fa3994b0d247904eb5a590a6c0e5c2f91aebdc24c39f8086338cdb6bd",".github/hypou-j59/j72_capture.py":"6818cb846c64fa62145ebb6fad3dcd92fc1e9ca1640ade1a59e10a911c7e94ee",".github/hypou-j59/j72_control.py":"2384b76135ec338dea4c7ea3fcec83d1a251b9430fc4f4f49d55afcd1bc8da47",".github/hypou-j59/j72_meta.py":"05b217e416a660f03b7c6c2c748f290d8896c3cb82485396c8ad1d196862964c",".github/hypou-j59/j73_capture.py":"b136563a5c74d47014c61f8ab63c1b44d80fc9bf6533c9785e30c1b322ec33a8",".github/hypou-j59/j73_control.py":"5b3b5ca581f63632ec8b8028e1bd31c06b0c045695d439d28fdd88e32ccf6ce9",".github/hypou-j59/j73_meta.py":"9d6eb579a6faabe20c28bc2443cef0b4d323f8a5a40c13277d357d477cb2584f",".github/hypou-j59/j74_capture.py":"6ee0f3c36aa53b31a29c00d062efce16904a6febf332037fe0066531be7ac71b",".github/hypou-j59/j74_control.py":"75ced5c3ee64bc3d06b90161dce7ecc3b5c4717ee77d04480c77940d4d0b146f",".github/hypou-j59/j74_meta.py":"28ee6df999d62dfa95161e7af735a95f970dc46dc2bbd18fa2323cefcd3b3862",".github/hypou-j59/j75_bucket.py":"0f83850c0789502b2cc48b3efb040f4f6f17561849409cc22df80c40f81da4db",".github/hypou-j59/j75_capture.py":"6c913cc3d38b55f5bb202cf305ad0d2b83b2dc5e36b68b58e9afd618ff4825b3",".github/hypou-j59/j75_control.py":"f56798cd9cfb0428f02302dc0c72fc4b61f4a207e962337531c7ab23a3abe53d",".github/hypou-j59/j75_inherited.py":"4d2122b2e13d4803dcf08b549440d2bdac596309041d52d80a702309fd061d36",".github/hypou-j59/j75_metadata.py":"614ef834b500a363820fd71dd893f088263c77f2c58f412335c8c6244245ce1e",".github/hypou-j59/j75_routines.py":"014c0c7c275c55cef50317e3bebb46c5bb046a6e8d879e9a0656ac59f1739636",".github/hypou-j59/j76_capture.py":"c1e2387cff00cf22a903f14dcf31334f48569e5246b27b66a193703021bb8fc5",".github/hypou-j59/j76_control.py":"91b7a97f89a017b0b40a24ff12bb0e6a608b94d5ca9bbc0d6ba9bdb8485a0a30",".github/hypou-j59/j76_inherited.py":"f3af59a658ba016a40ad941a0be24a9e0303cafe50568c02994d37bb3d0ed06f",".github/hypou-j59/j76_meta.py":"c9aa2afbef1e702492275828774df172f038b123e987a63f6d4dfe4c233a55d8",".github/hypou-j59/j77_assembly_held.py":"f3572868623dc9c7b6b9af9d8ab8c08b705dcd1c0f1f9df14e8dacb45b7e69df",".github/hypou-j59/j77_catalog_projection_held.py":"183cf9788e8b6d2c51d6614c0d77b4ebcdd525a56d1c8abb3b3088908bbacd84",".github/hypou-j59/j77_control.py":"daaddc5ec668d74bdceabe0c43b040c85cc54baef0ed916e21949a5908e670a5",".github/hypou-j59/j77_deparse_held.py":"ad0e8fa183057b9fb964d43c278436d357fb8c61a947c0e41a0eff11570d806d",".github/hypou-j59/j77_dependencies_adapter_held.py":"f3c6729d58b22739207a0f0efe0bca4fdb036a75b4125b986cab7950b5b23dd1",".github/hypou-j59/j77_dependency_held.py":"8264a383d4b33ba75d5e58c1f6eab1a2175c42472b1388e059496d091166c1e4",".github/hypou-j59/j77_items_policy_held.py":"676414a77b9116278126a47be063681159031f0c78c9a45ca0f931e97e216d75",".github/hypou-j59/j77_legacy_invariant_held.py":"d8fb77f1878e5c7b8c6aad327e267a1c0aa04933b0b3346c9c8b575521174b8e",".github/hypou-j59/j77_new_capture_held.py":"8c0495d512e73790123d40ed5a902f00e2239754d726308347eaea7309d77169",".github/hypou-j59/j77_pg_metadata_held.py":"a84a308b461bd7af1e1d22c142831e9c1797545df532e054587dcf5ee79f13d8",".github/hypou-j59/j77_profile_view_held.py":"fb1c1c33920c16beac1a4013bfcf060012f81f56eee7364c3d54b02d88966c48",".github/hypou-j59/j77_source_held.py":"c7aa4f286c6d2b71dd84ba4cc248087bb50aa3db627793f5f15465cc26d2bc28",".github/hypou-j59/j77_typed_held.py":"e5846ea076a1bb7c3803a7812d78ebf77ed5a911afe7f4fc25d375ac969d5845",".github/hypou-j59/j78_200_201_held.py":"684175e6a27cb24d3f875107806c83c25aab4d1324551ebb6c05a991ae378877",".github/hypou-j59/j78_bridge_held.py":"51d46682dabbf29348a568b337d9bcf4d5796b1d07fb7df899bcbcff51a7c5c1",".github/hypou-j59/j78_capture_held.py":"a8e814c6950da46c22e386aebbecdab61d855a7bfbecf9d18bde6cc69516b0ec",".github/hypou-j59/j78_complement_held.py":"717bfe50d841a00982da880402edcc8ced52acf9c6adf9338f6ad32114707bea",".github/hypou-j59/j78_control.py":"b7bc657dcbec1eb24dd0fceacb155110a797bdc4909cc63660fc2149df2657b9",".github/hypou-j59/j78_handoff_digest_held.py":"536faf5c66170fb63ef281d938d8e54eac9df2c165ecee1e22be77084f1b7bd7",".github/hypou-j59/j78_predecessor_held.py":"63cced1595abf129a5a3757430be4e3baeb4552d1428315f56e2fe1bf7ffeea6",".github/hypou-j59/j79_avatar_routines_held.py":"f92e5fd6e30c753d8000a6070ff044f3b7c34bc4dee5367c0d81f93ae591b9b9",".github/hypou-j59/j79_avatar_tables_held.py":"f4201c7ec5989ef311a6293dea5d117a8962d869d46268724fbd2cc3a61c38c3",".github/hypou-j59/j79_avatar_trigger_policy_held.py":"7e1147d2c8e3e87a6fa71eb124b5be1e065f4616738877155a85fc7d9f26a755",".github/hypou-j59/j79_capture_held.py":"328d7caa0e96b9ca520a85e9f808de9c4571c22311e24c523a5032befc89b440",".github/hypou-j59/j79_complement_held.py":"d50895e793efdb86d365fe1ff492c844b0ccac68c658a9ea1ae3ff9608f59ff0",".github/hypou-j59/j79_control.py":"a0a228518ffe1cc0a2ba88ac1d9759c47c7aad2e59b055cc4bbc8f99af3f537d",".github/hypou-j59/j79_handoff201_held.py":"93bae8a7d2a6c690bc99826a113180e2730db7052308a27d08df1a536a99864f",".github/hypou-j59/j79_predecessor_held.py":"3e3f72bc88df3245c3c3cb21f5473bdd1bfde626fddffbb3113b95311db20e69",".github/hypou-j59/j79_source_held.py":"62109ea01ea6c23f10527153aab13bfa89cfbc178bef989f2f4c3cae08164f2c",".github/hypou-j59/launch.py":"8afab315da97cff85e133ac381ea1acb73ddec4e733fcfb5b67265d6459d945b",".github/hypou-j59/logical.py":"8bc4565ce5a71dab880cb9e6a26fb64dc24b7b1ea10dc9900e0efaba00e6e638",".github/hypou-j59/physical.py":"3f4bb0ca95bd05bfbfd2b6707dcbaac3bf0dd132d3f6e5729cae6dfca8305232",".github/hypou-j59/stock.py":"46ad448598b74dba5852cbe77439f6eb02db084fd2ea887a2061881a321f1c99",".github/hypou-j59/stock_origin.sql":"6a8ba763ff72b0de3594cb653becea41d4e8bca26ece635e386aaba037936363","supabase/migrations/20260905120000_security_hardening.sql":"67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809","supabase/migrations/20260905130000_fix_send_message_media_validation.sql":"33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60","supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql":"7c4dd9e8b342136b4d544d11a3081fbe8ff8b0c13632a873c9cd80b29b97b12a","supabase/migrations/20260921120000_add_wishlist_items.sql":"e7d915113545f82ba834f4616108767671f985fcd5a5680e3acfb8eb1e1d46da","supabase/migrations/20260922120000_add_item_moderation.sql":"07853307ac78b42c7d41e097f89aa7c3343accb1a88e319fca9bc584875da716","supabase/migrations/20260922150000_cash_only_proposals.sql":"22d7e2d56b6b1e4c621845e8c5fb367a4a21322dd6d270c8868644ef6451fe47","supabase/migrations/20260925120000_keep_deleted_items_deleted.sql":"86726bcd862710356769fc713f5c3a5f946a6fcf4ae339856d2e8ff9551457da","supabase/migrations/20260925130000_resolve_audit_findings.sql":"0d1ec01eb1365464d8c00058d9aef54dbcaf0104d55dab6b98d73a4b93f6c2d6","supabase/migrations/20260926140000_fix_media_validation_and_interests.sql":"acd097869743c69aeb8b82f1eb7050aaa89b13deba57fde0f725793a4211d7fa","supabase/migrations/20260927120000_close_proposal_write_bypass.sql":"7e3e953330e8e5f278c81c275182b43809cdd3abe0fe7d52136dc6610ddb5665","supabase/migrations/20260927121000_paginate_conversations.sql":"1c0801d8a24cdee8265c3e94f5f3ecc7058bb075dd277a35088b787923393360","supabase/migrations/20260927122000_ai_consent.sql":"081291eab29a486ceadab75ace187e465be44adbd19dc78b3c8a12aa52deedfe","supabase/migrations/20260927123000_background_jobs.sql":"beb42965b8d26f5806bae74c6ce260d63202e869bae69f461e4fca34eefd50ac","supabase/migrations/20260927124000_scope_message_events.sql":"420590300442edacf3ed6f90b72ac0cdd899cfcb7987a4b49b80ded9aa962b27","supabase/migrations/20260927125000_restore_staff_mfa.sql":"0c7374ccdd2f44bba252963d0197ab38651a50272da5b24c897f4a095ccfc050","supabase/migrations/20260927125100_queue_wishlist.sql":"d382cc7952f82aecc035c490d1509b548d32e1f737c0ce1b05f99171cf1fafec","supabase/migrations/20260927125200_background_worker_schedule.sql":"20e0a59f7732b4d0610fe6295d22f846f92fcc1783ff8687b6427b92554caa7b","supabase/migrations/20260927125300_rls_statement_identity.sql":"2a315872f9b78853630aa70bff90a04baab17025e33b9beb9a61ab80b2c16209","supabase/migrations/20260927125400_push_outbox.sql":"b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","supabase/migrations/20260927130000_queue_account_deletion.sql":"02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","supabase/migrations/20260927131000_bound_feed_work.sql":"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","supabase/migrations/20260927132000_environment_media_origin.sql":"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","supabase/migrations/20260927133000_atomic_staff_roles.sql":"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","supabase/migrations/20260927134000_indexed_recommendation_candidates.sql":"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","supabase/migrations/20260927135000_bound_background_concurrency.sql":"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql":"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","supabase/migrations/20260928120000_cache_staff_read_authorization.sql":"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","supabase/migrations/20261003190000_profile_wishlist.sql":"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","supabase/migrations/20261003210000_adaptive_swap.sql":"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","supabase/migrations/20261003210100_feed_metrics.sql":"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","supabase/migrations/20261003210200_fix_feed_pool_type.sql":"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","supabase/migrations/20261005120000_private_item_media.sql":"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","supabase/migrations/20261005121000_approximate_coordinates.sql":"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","supabase/migrations/20261005122000_match_pagination.sql":"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","supabase/migrations/20261006120000_security_remediation.sql":"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","supabase/migrations/20261019120000_item_inventory.sql":"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","supabase/migrations/20261021230000_deleted_chat_media_cleanup.sql":"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","supabase/migrations/20261021233000_unreferenced_item_upload_cleanup.sql":"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","supabase/migrations/20261022050000_release_deleted_trade_inventory.sql":"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","supabase/migrations/20261022060000_unreferenced_video_upload_cleanup.sql":"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","supabase/migrations/20261022080000_restrict_call_expiry_rpc.sql":"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","supabase/migrations/20261022090000_restrict_public_status_helpers.sql":"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","supabase/migrations/20261022100000_restrict_legacy_waitlist_position.sql":"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","supabase/migrations/20261022110000_filter_hidden_items_from_public_ratings.sql":"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","supabase/migrations/20261022120000_restrict_legacy_nearby_items_rpc.sql":"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","supabase/migrations/20261022130000_scope_item_media_metadata_select.sql":"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","supabase/migrations/20261022140000_serialize_video_like_toggles.sql":"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","supabase/migrations/20261022150000_private_video_likes.sql":"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","supabase/migrations/20261022160000_escape_wishlist_like_wildcards.sql":"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","supabase/migrations/20261022170000_restrict_video_view_counter.sql":"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","supabase/migrations/20261022180000_restrict_authenticated_rpc_surface.sql":"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","supabase/migrations/20261022190000_local_qa_business_guards.sql":"a19762e407a34699e6f6c4194312fc6d6a32975d1d80a0060ca78b1187af481c","supabase/migrations/20261022200000_media_cleanup_and_push_eligibility.sql":"3961de64e2e9416132373c23cea6acd0cf4c4f17cabafee810125a5e48cd1b69","supabase/migrations/20261022210000_qa_privacy_and_signup_limits.sql":"2757bcdb360a18b117de76e0e53c919b5d93331c5041f7800136fce6035e648a","supabase/migrations/20261022220000_profile_signup_default.sql":"46b68650f814a38e9563f9bd7f49c098d69b428bb29a8a69e93c19d7a638947b","supabase/migrations/20261022230000_proposal_retry_and_push_revalidation.sql":"cb1d7d5ba48fbe085f699d7aa87d9ce8ce4a4aa03b8b704e5c9eeafca96e7684","supabase/migrations/20261022233000_accepted_trade_media_guard.sql":"7d773ac97855d8934c56aa7c8737805c0827b75feacdf187df58a5b90c7ad3b9","supabase/migrations/20261022234000_profile_validator_permissions.sql":"19a243846372ab7c5d159f1c6135e18dfdd8d3464f77eb56ef7808e71cc83645","supabase/migrations/20261022235000_unicode_whitespace_validation.sql":"3263cafa35a0327c957ab8397c3ac23ac19d958f1551671e3bf65d98ece227b1","supabase/migrations/20261022235500_preserve_legacy_profile_updates.sql":"59ce0fe1611de838a3ce38a46be64d83d9b3a39f9a0b9fdc40033bf08c88422e","supabase/migrations/20261022235900_item_price_and_condition_bounds.sql":"c7cd1a361072a17f0ec76e25b4ea522d162e1b57f96c620c906c04f38f8024d8","supabase/migrations/20261023000000_bound_public_signup_quota.sql":"3db566b7f4a8d832671f9f577b732b7f004f88e059acd58cc633cc0bcc46b09f","supabase/migrations/20261023100000_public_profile_completed_trades.sql":"def3bd5903ffc249f7c68ac1da54676b74cfad50d4a8752adaff34381b191dd9","supabase/migrations/20261023103000_blocked_profile_directory_access.sql":"915dc5e9bd40efcf8f4fb6f21769e4563572464255452d93ca446e10145b9ce1","supabase/migrations/20261107214000_chat_text_send_idempotency.sql":"306b94715e90dca531f2234ec49cb9d6194fd9a14ffa1d108b36f4a6053d0f05","supabase/migrations/20261107221000_preserve_referenced_avatar_during_cleanup.sql":"64675701b777239f407b7cad5b48b7aa43f059d5850d7a47eadc509350f48954","supabase/migrations/20261107222000_queue_abandoned_avatar_cleanup.sql":"d8a7535a279fb67f62e3e9b0aa18f8816c73812b48463d11b3e78f8eaffe9126","supabase/migrations/20261107223000_serialize_avatar_cleanup_and_publication.sql":"8021b77c4baea6a39373a90988435fa21457084f121880fdc1b19082b4960977","supabase/migrations/20261107224000_retire_avatar_cleanup_paths.sql":"44e3a0764f06c214729cff13d103e818fc01f11270c38ca5405ff2b2a6c0a90c","supabase/migrations/20261107225000_limit_avatar_deletion_to_workers.sql":"4551728e0d6150da5d660ac6413e31c90836c2acb3ff3273fa92feb75303b505"}
def ck(ok):
 if not ok:raise ValueError('HOLD')
ck(root.resolve(strict=True)==root)
dirs={str(d) for p in pins for d in Path(p).parents if str(d)!='.'}
seen=set()
def badwalk(e):raise e
for here,children,files in os.walk(root,followlinks=False,onerror=badwalk):
 rel=Path(here).relative_to(root)
 if rel==Path('.') and '.git' in children:
  ck(not (root/'.git').is_symlink());children.remove('.git')
 for child in children:
  d=Path(here)/child; ck(str(d.relative_to(root)) in dirs and not d.is_symlink())
 for name in files:
  f=Path(here)/name;p=str(f.relative_to(root));ck(p in pins and p not in seen and stat.S_ISREG(f.lstat().st_mode) and 0<f.stat().st_size<=4194304)
  ck(hashlib.sha256(f.read_bytes()).hexdigest()==pins[p]);seen.add(p)
ck(seen==set(pins))
pkg=root/'.github/hypou-j59'
sys.path.append(str(pkg))
import j79_control
ck(len(sys.argv)==15 and len(sys.argv[4])==32 and all(v in "0123456789abcdef" for v in sys.argv[4]))
ids=tuple(int(v) for v in sys.argv[5:13])
ck(len(ids)==8 and len(set(ids))==8 and all(1<=i<=4294967295 and str(i)==v for i,v in zip(ids,sys.argv[5:13])))
pair=ids[:2];media=ids[2:4];cleanup=ids[4:6];avatar=ids[6:]
bucket=sys.argv[13];ck(len(bucket)==64 and all(v in "0123456789abcdef" for v in bucket))
prior=("732d0836597bcfa3af4ec77766a1220124b46162",53211100495,164779903156,18430926534,60091,"d4fc33333880de538a45c3746c2410db2b8f6728a34a529500af336e5e4e5bda",20050,"838766d0712bba28e552a8d4cdff43df6a55edb386ed196a5e17eb72064b0eee")
x=j79_control.run(root,sys.argv[2],Path(sys.argv[3]),sys.argv[14],prior,sys.argv[4],pair,media,cleanup,avatar,bucket)
ck(type(x)is tuple and len(x)==7 and type(x[0])is tuple and len(x[0])==4 and all(type(i)is int for i in x[0]) and x[0]==(202,203,204,205))
for i,val in enumerate((pair,media,cleanup,avatar),1):ck(type(x[i])is tuple and len(x[i])==2 and all(type(q)is int for q in x[i]) and x[i]==val)
ck(type(x[5])is str and x[5]==bucket and type(x[6])is int and 1<=x[6]<=4294967295)
sys.stdout.write("P"+str(x[6])+"!")
J79_PINNED
)
[[ $j79_policy_packet =~ ^P[1-9][0-9]{0,9}!$ ]]
j79_policy_oid=${j79_policy_packet:1:${#j79_policy_packet}-2}
unset j79_policy_packet
((j79_policy_oid<=4294967295))
unset j79_stamp
j79_projected_stock_fingerprint(){
  [[ $j79_policy_oid =~ ^[1-9][0-9]{0,9}$ ]] && ((j79_policy_oid<=4294967295)) || return 1
  [[ $j65_upload_oid =~ ^[1-9][0-9]{0,9}$ && $j65_update_oid =~ ^[1-9][0-9]{0,9}$  && $j68_read_oid =~ ^[1-9][0-9]{0,9}$ && $j68_write_oid =~ ^[1-9][0-9]{0,9}$ && $j72_image_oid =~ ^[1-9][0-9]{0,9}$ && $j72_video_oid =~ ^[1-9][0-9]{0,9}$ && $j75_avatar_insert_oid =~ ^[1-9][0-9]{0,9}$ && $j75_avatar_update_oid =~ ^[1-9][0-9]{0,9}$ ]] || return 1
  dbread "select case when (select count(*) from pg_policy p where p.polrelid='storage.objects'::regclass and ((p.polname='Suspended users cannot upload storage' AND p.oid=${j65_upload_oid}::oid) OR (p.polname='Suspended users cannot update storage' AND p.oid=${j65_update_oid}::oid) OR (p.polname='Authorized item media readers' AND p.oid=${j68_read_oid}::oid) OR (p.polname='Item uploads must belong to an existing owned item' AND p.oid=${j68_write_oid}::oid) OR (p.polname='Owners can remove unreferenced item image uploads' AND p.oid=${j72_image_oid}::oid) OR (p.polname='Owners can remove unreferenced item video uploads' AND p.oid=${j72_video_oid}::oid) OR (p.polname='Avatar writers must have an active identity' AND p.oid=${j75_avatar_insert_oid}::oid) OR (p.polname='Avatar updates require active identity' AND p.oid=${j75_avatar_update_oid}::oid) OR (p.polname='Avatar deletion requires server cleanup' AND p.oid=${j79_policy_oid}::oid)))=9 then (select md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname not in ('Participants can read private chat media','Participants can upload own private chat media','Owners can delete private chat media','Anyone can view item videos storage', 'Authenticated users can upload chat media', 'Authenticated users can upload item videos', 'Avatar images are publicly accessible', 'Item images are publicly accessible', 'Public can view chat media', 'Users can delete item images', 'Users can delete own avatar', 'Users can delete own chat media', 'Users can delete own item videos', 'Users can update item images', 'Users can update own avatar', 'Users can update own chat media', 'Users can update own item videos', 'Users can upload item images', 'Users can upload own avatar', 'Users can upload own chat media', 'Users can upload own item videos') and NOT ((p.polname='Suspended users cannot upload storage' AND p.oid=${j65_upload_oid}::oid) OR (p.polname='Suspended users cannot update storage' AND p.oid=${j65_update_oid}::oid) OR (p.polname='Authorized item media readers' AND p.oid=${j68_read_oid}::oid) OR (p.polname='Item uploads must belong to an existing owned item' AND p.oid=${j68_write_oid}::oid) OR (p.polname='Owners can remove unreferenced item image uploads' AND p.oid=${j72_image_oid}::oid) OR (p.polname='Owners can remove unreferenced item video uploads' AND p.oid=${j72_video_oid}::oid) OR (p.polname='Avatar writers must have an active identity' AND p.oid=${j75_avatar_insert_oid}::oid) OR (p.polname='Avatar updates require active identity' AND p.oid=${j75_avatar_update_oid}::oid) OR (p.polname='Avatar deletion requires server cleanup' AND p.oid=${j79_policy_oid}::oid))) else 'HOLD' end"
}

stage=j79_post_isolation
verify_app_sterile_pair
verify_app_workers_off
verify_app_no_pgnet
verify_app_no_pgcron
verify_app_base_unchanged
[[ "$(app_base_owner_acl_fingerprint)" = "$app_base_owner_before" && "$(j59_other_defaults)" = "$j59_other_defaults_before" ]]
[[ "$(j79_projected_stock_fingerprint)" = "$app_storage_base_policy_before" && "$(app_auth_base_trigger_fingerprint)" = "$app_auth_base_trigger_before" && "$(app_publication_fingerprint)" = "$app_publication_before" ]]
[[ "$(dbread "SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets) AND (SELECT count(*) FROM storage.buckets WHERE id IN ('chat-media','item-images','item-videos') AND public IS FALSE)=3 AND NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id IN ('chat-media','item-images','item-videos')) AND NOT EXISTS(SELECT 1 FROM pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can upload own chat media','Users can update own chat media','Public can view chat media','Item images are publicly accessible','Anyone can view item videos storage'))")" = "BUCKET:$j68_bucket_sha" ]]
unset j65_upload_oid j65_update_oid j66_bucket_sha j68_read_oid j68_write_oid j68_bucket_sha j72_image_oid j72_video_oid j75_avatar_insert_oid j75_avatar_update_oid j79_policy_oid
peer_get empty
j79_scope_complete=true
app_prefix_complete=true
probe_ok=true; stage=passed
