import { deleteAccount } from "./handler.mjs"
Deno.serve(req => deleteAccount(req, Deno.env.get("SUPABASE_URL"), Deno.env.get("SUPABASE_SERVICE_ROLE_KEY"), fetch))
