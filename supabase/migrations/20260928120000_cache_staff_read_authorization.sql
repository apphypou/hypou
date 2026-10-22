-- Staff membership and MFA are constant within a statement. Evaluate the full
-- authorization check once instead of repeating role lookups for every row.
ALTER POLICY "Staff can view messages" ON public.messages
  USING ((SELECT public.is_staff(auth.uid())));
ALTER POLICY "Staff can view items" ON public.items
  USING ((SELECT public.is_staff(auth.uid())));
