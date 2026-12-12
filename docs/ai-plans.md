# AI plans: setup

The app offers two plans: **Pro** (paid via Midtrans or a voucher) and **BYOK** (own API key).
**Free with ads** is shelved: AdMob only serves real ads to apps listed in a supported store, and this app isn't listed yet.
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

Codes are exactly 7 letters or digits (the app shows 7 boxes); the database rejects anything else.

```sql
-- 20 single-use codes, 7 days of Pro, valid for 30 days
select * from public.generate_vouchers(20, 7, 1, now() + interval '30 days', 'Launch week');
-- One shared code you choose yourself, for up to 100 people
insert into public.vouchers (code, duration_days, max_redemptions) values ('PROMO07', 7, 100);
-- Turn a code off
update public.vouchers set active = false where code = 'PROMO07';
```

## Midtrans

1. In the Midtrans dashboard (start with Sandbox), copy the **Server Key**.
2. Set Edge Function secrets (Supabase dashboard → Edge Functions → Secrets):
   - `MIDTRANS_SERVER_KEY` = the server key
   - `MIDTRANS_PRODUCTION` = `false` for sandbox, `true` for live
3. Midtrans dashboard → Settings → Payment → **Payment Notification URL**:
   `https://<project-ref>.supabase.co/functions/v1/midtrans-webhook`
4. Each purchase is one-time (not auto-renewing). Buying again while Pro is still running adds the days at the end.

## AdMob (shelved)

The server side still exists (`ad_rewards`, `ai_credits`, `ai_grant_ad_credit`, Edge Function `admob-reward`), so nothing
needs to change there. To bring Free with ads back once the app is in a supported store:

1. Restore the app code from commit `80c1dbf`: `data/ads/RewardedAds.kt`, `ui/components/RewardedAdSheet.kt`, the
   `play-services-ads` dependency, the `ADMOB_*` fields in `app/build.gradle.kts` and the manifest `APPLICATION_ID`.
2. Add `AiPlan.FREE` back to `AiPlan.choices`.
3. AdMob app ID and the rewarded unit `menu_main` are already in `local.properties` (`ADMOB_APP_ID`, `ADMOB_REWARDED_ID`).
4. Turn on server-side verification on the unit, with callback
   `https://<project-ref>.supabase.co/functions/v1/admob-reward`.
5. Keep `allow_client_ad_rewards = false` in production.
