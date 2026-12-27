# Source only from the reviewed pinned J42b2-derived runner in its separate fixture phase.
fixture_policy() {
  local action=${1:-}
  [[ $# -eq 1 && ( $action = install || $action = verify ) ]] || return 1
  [[ ${HYPOU_FIXTURE_OBSERVER:-} = /* && -f $HYPOU_FIXTURE_OBSERVER && ! -L $HYPOU_FIXTURE_OBSERVER ]] || return 1
  # inspect_network's internal statements rely on errexit; validate each prerequisite
  # explicitly too, so conditional invocation cannot hide an earlier failed check.
  local observed_index observed_v6
  check_filter || return 1
  inspect_network_meta "$cid" "$mid" "$aid" || return 1
  observed_index=$(read_bridge_ifindex) || return 1
  [[ $observed_index = "$ifindex" ]] || return 1
  observed_v6=$(sudo -n sysctl -n "$key") || return 1
  [[ $observed_v6 = 1 ]] || return 1
  inspect_network fixture_policy "$cid" "$mid" "$aid" || return 1
  verify_three_members || return 1
  assert_private_namespace "$cid" "$pid" "$probe_inode" "$dbip" &&
  assert_private_namespace "$mid" "$mpid" "$mail_inode" "$mailip" &&
  assert_private_namespace "$aid" "$apid" "$auth_inode" "$authip" || return 1
  sudo -n /usr/bin/python3 -I "$HYPOU_FIXTURE_OBSERVER" "$action" "$mark" "$subnet" \
    "$pid" "$probe_inode" "$dbip" "$mpid" "$mail_inode" "$mailip" "$apid" "$auth_inode" "$authip" || return 1
  check_filter && verify_three_members || return 1
}
