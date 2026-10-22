-- Only executed by scale-local.mjs against its fixed disposable Docker database.
BEGIN;
SET LOCAL session_replication_role=replica;
INSERT INTO auth.users(id,aud,role,email,raw_app_meta_data,raw_user_meta_data,created_at,updated_at)
 SELECT md5('scale-user-'||n)::uuid,'authenticated','authenticated','scale-'||n||'@example.invalid',
 '{"provider":"email","providers":["email"]}'::jsonb,'{}'::jsonb,now(),now()
 FROM generate_series(1,10000) n ON CONFLICT(id) DO NOTHING;
INSERT INTO public.profiles(user_id,display_name,onboarding_completed,chat_terms_accepted_at)
 SELECT md5('scale-user-'||n)::uuid,'Pessoa fictícia '||n,true,now() FROM generate_series(1,10000) n ON CONFLICT(user_id) DO NOTHING;
INSERT INTO public.profile_directory(id,user_id,display_name,onboarding_completed)
 SELECT id,user_id,display_name,onboarding_completed FROM public.profiles ON CONFLICT(user_id) DO NOTHING;
INSERT INTO public.items(id,user_id,name,description,category,market_value,status)
 SELECT md5('scale-item-'||n)::uuid,md5('scale-user-'||((n-1)%10000+1))::uuid,
 'Produto fictício '||n,'Produto sintético para teste local','Eletrônicos',10000,'active'
 FROM generate_series(1,100000) n ON CONFLICT(id) DO NOTHING;
INSERT INTO public.item_images(id,item_id,image_url,position)
 SELECT md5('scale-image-'||n)::uuid,md5('scale-item-'||n)::uuid,'https://example.invalid/fixture.jpg',0
 FROM generate_series(1,100000) n ON CONFLICT(id) DO NOTHING;
INSERT INTO public.matches(id,item_a_id,item_b_id,user_a_id,user_b_id,status)
 SELECT md5('scale-match-'||n)::uuid,md5('scale-item-'||n)::uuid,md5('scale-item-'||(n%10000+1))::uuid,
 md5('scale-user-'||n)::uuid,md5('scale-user-'||(n%10000+1))::uuid,'accepted'
 FROM generate_series(1,10000) n ON CONFLICT(id) DO NOTHING;
INSERT INTO public.conversations(id,match_id)
 SELECT md5('scale-conversation-'||n)::uuid,md5('scale-match-'||n)::uuid FROM generate_series(1,10000) n ON CONFLICT(id) DO NOTHING;
INSERT INTO public.messages(id,conversation_id,sender_id,recipient_id,content,created_at)
 SELECT md5('scale-message-'||n)::uuid,md5('scale-conversation-'||((n-1)%10000+1))::uuid,
 md5('scale-user-'||((n-1)%10000+1))::uuid,md5('scale-user-'||(n%10000+1))::uuid,
 'Mensagem fictícia '||n,'2026-01-01'::timestamptz+n*interval '1 second'
 FROM generate_series(1,1000000) n ON CONFLICT(id) DO NOTHING;
COMMIT;
ANALYZE;
