# AI plans: setup

Three plans: **Pro** (paid via Midtrans or a voucher), **Free** (one rewarded ad = one AI credit), **BYOK** (own API key).
Settings live in `public.ai_config` and can be changed without a new app release.

| Column | Default | Meaning |
|---|---|---|
| `pro_price_idr` / `pro_period_days` | 25000 / 30 | Price and length of one Pro purchase |
| `pro_daily_limit` | 50 | Pro AI requests per rolling 24 h |
| `free_daily_ad_limit` | 5 | Rewarded ads (credits) per user per 24 h |
| `proxy_global_daily_limit` | 2000 | All Pro/Free requests per 24 h, as a cost ceiling |
| `server_model` | '' | Model for ai-proxy; empty uses `model` |
| `allow_client_ad_rewards` | false | Test mode for AdMob test ads. **Keep false in production.** |

## Vouchers

```sql
-- 20 single-use codes, 7 days of Pro, valid for 30 days
select * from public.generate_vouchers(20, 7, 'LAUNCH', 1, now() + interval '30 days', 'Launch week');
-- One shared code for up to 100 people
insert into public.vouchers (code, duration_days, max_redemptions) values ('PROMO7', 7, 100);
-- Turn a code off
update public.vouchers set active = false where code = 'PROMO7';
```

## Midtrans

1. In the Midtrans dashboard (start with Sandbox), copy the **Server Key**.
2. Set Edge Function secrets (Supabase dashboard → Edge Functions → Secrets):
   - `MIDTRANS_SERVER_KEY` = the server key
   - `MIDTRANS_PRODUCTION` = `false` for sandbox, `true` for live
3. Midtrans dashboard → Settings → Payment → **Payment Notification URL**:
   `https://<project-ref>.supabase.co/functions/v1/midtrans-webhook`
4. Each purchase is one-time (not auto-renewing). Buying again while Pro is still running adds the days at the end.

## AdMob

1. Until real IDs exist, the app uses Google's test IDs. Test ads never send SSV callbacks, so to test the full flow
   set `allow_client_ad_rewards = true`, then set it back to `false`.
2. For real ads, add the IDs to `local.properties`:
   ```
   ADMOB_APP_ID=ca-app-pub-xxxxxxxx~yyyyyyyy
   ADMOB_REWARDED_ID=ca-app-pub-xxxxxxxx/zzzzzzzz
   ```
3. AdMob → the rewarded ad unit → **Server-side verification** → callback URL:
   `https://<project-ref>.supabase.co/functions/v1/admob-reward`
4. Optional secret `ADMOB_REWARDED_AD_UNIT` = the rewarded ad unit ID, so only that unit grants credits.
