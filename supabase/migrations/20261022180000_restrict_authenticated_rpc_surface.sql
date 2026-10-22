REVOKE EXECUTE ON FUNCTION
  public.accept_match(uuid),
  public.admin_set_user_suspension(uuid, text, boolean),
  public.cancel_match(uuid),
  public.confirm_trade_delivery(uuid),
  public.get_my_matches(),
  public.is_conversation_blocked(uuid),
  public.is_conversation_participant(uuid),
  public.is_item_owner(uuid),
  public.is_match_participant(uuid),
  public.reject_match(uuid),
  public.set_app_presence(boolean),
  public.soft_delete_item(uuid)
FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION
  public.accept_match(uuid),
  public.admin_set_user_suspension(uuid, text, boolean),
  public.cancel_match(uuid),
  public.confirm_trade_delivery(uuid),
  public.get_my_matches(),
  public.is_conversation_blocked(uuid),
  public.is_conversation_participant(uuid),
  public.is_item_owner(uuid),
  public.is_match_participant(uuid),
  public.reject_match(uuid),
  public.set_app_presence(boolean),
  public.soft_delete_item(uuid)
TO authenticated, service_role;
