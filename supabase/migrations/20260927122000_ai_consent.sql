CREATE TABLE public.ai_consent_receipts (
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  purpose text NOT NULL CHECK (purpose IN ('moderation','price')),
  version text NOT NULL,
  granted_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(user_id,purpose)
);
ALTER TABLE public.ai_consent_receipts ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.ai_consent_receipts FROM PUBLIC, anon, authenticated;
GRANT SELECT ON public.ai_consent_receipts TO authenticated;
CREATE POLICY "Users read their AI consent receipts" ON public.ai_consent_receipts
  FOR SELECT TO authenticated USING (user_id = (SELECT auth.uid()));
GRANT ALL ON public.ai_consent_receipts TO service_role;
