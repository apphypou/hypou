-- auth.uid() is constant for a statement. InitPlans avoid evaluating the JWT
-- for every candidate row while leaving all row-dependent checks intact.
DO $$
DECLARE policy record; expression text;
BEGIN
  FOR policy IN SELECT * FROM pg_policies WHERE schemaname='public' LOOP
    IF policy.qual LIKE '%auth.uid()%' AND policy.qual NOT LIKE '%SELECT auth.uid()%' THEN
      expression := replace(policy.qual,'auth.uid()','(SELECT auth.uid())');
      EXECUTE format('ALTER POLICY %I ON public.%I USING (%s)',policy.policyname,policy.tablename,expression);
    END IF;
    IF policy.with_check LIKE '%auth.uid()%' AND policy.with_check NOT LIKE '%SELECT auth.uid()%' THEN
      expression := replace(policy.with_check,'auth.uid()','(SELECT auth.uid())');
      EXECUTE format('ALTER POLICY %I ON public.%I WITH CHECK (%s)',policy.policyname,policy.tablename,expression);
    END IF;
  END LOOP;
END;
$$;
