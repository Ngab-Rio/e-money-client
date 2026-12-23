-- Grant permissions to authenticated role for all core tables
-- This ensures Supabase REST API (PostgREST) allows access to authenticated users under RLS policies.

grant usage on schema public to authenticated;

grant select, insert, update, delete on table public.wallets to authenticated;
grant select, insert, update, delete on table public.categories to authenticated;
grant select, insert, update, delete on table public.transactions to authenticated;
grant select, insert, update, delete on table public.budgets to authenticated;

