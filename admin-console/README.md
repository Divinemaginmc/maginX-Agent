# Magin X Admin Console

A static, standalone owner console for the Magin ID backend. It uses the Supabase publishable key only; every operator RPC validates the Magin session and allowlist on the server. The Brain editor stores shared knowledge/response guidance, while MCP plugins, skills, and image prompts publish to the versioned global catalog. Browser code never uses the legacy project-wide owner key.

## Local preview

From the repository root:

```sh
python3 -m http.server 4188 --bind 0.0.0.0 --directory admin-console
```

Open `http://localhost:4188` in a local browser. The static server is for preview only; it is not the production hosting configuration.

## Before production use

1. The production database migration has been applied to the Magin ID Supabase project. It seeds `jevibeapexer@gmail.com` as the initial operator; sign-in still requires that active Magin ID account.
2. Host this directory on an approved HTTPS origin. The console only uses the publishable Supabase key; privileged RPCs validate the short-lived Magin session and allowlist server-side.
3. Test login, role denial, account suspension/restoration, announcements, and audit logging before relying on the console for live operations.

For another environment, apply the matching migration in `supabase/migrations/` before hosting this client.

Additional admins must use a Gmail address that already belongs to an active Magin ID account. Do not put a service-role key in this directory.
