# Harvey chat simulator

Run Harvey’s Telegram and Discord command handlers against an isolated H2 database in memory. The simulator does not load bot credentials, connect to chat platforms, use a real wallet or call an AI service. Use fictional data only. Local logs may include questions and simulated transactions.

## Start

Use Java 21 from the repository root. On Windows run `.\gradlew.bat simulate`. On Linux or macOS run `./gradlew simulate`. Open [the simulator](http://127.0.0.1:8787/) and keep the terminal open. Ctrl+C stops the server. Restart it after editing resources or code.

Each tab starts with fresh data. **Zurücksetzen** and reloading create a new session. Up to twelve sessions stay in memory. Opening more evicts the least recently used session. Telegram and Discord have separate user IDs and share the session’s demo treasury. Each platform has a group transcript and a separate private chat per user. Private replies to group commands appear as labelled previews in the test group. **Testguthaben** shows current balances for the selected platform. **Diagnose** shows the command, role and account check.

## Try a conversation

1. Send `/ask mining`, `/ask jokes` or `/ask welche Token werden unterstützt`. The local FAQ matcher runs with no AI rater or writer. **Erkannt** shows its topic or an ambiguous result.
2. Reply to the sample message about hard drives with `/joke de auto`. Try `/joke help` and `/roastme de`. In a Telegram group select **Anonym** and compare `/roastme de` with `/bal`. Messages from **Harvey (Bot)** are ignored.
3. As Mia send `/tip 10 SIGNA @Luca` or reply to Luca with `/tip 10 SIGNA` on Telegram. Switch to Luca and inspect `/bal here` and `/history`.
4. As Mia send `/drop 30 SIGNA 2`. Switch to Luca, click **Anteil holen** twice, then claim as Alex or advance time by one hour to refund unclaimed shares. The UTC test clock and countdown track expiry. Claims update the original message. Once all shares are claimed or the drop expires, the button disappears.
5. Try `/deposit`, **Einzahlung**, `/fees`, `/withdraw DEMO 10 SIGNA` and `/withdraw DEMO 0 SIGNA`. Only the fictional destination DEMO is accepted. The demo credits Harvey with 0.5% in the withdrawn currency, rounded down to eight decimals. The fixed network fee of 0.01 SIGNA comes out of a SIGNA withdrawal. TRT withdrawals require that fee separately in SIGNA. No transfer is signed or broadcast.
6. Try `/swap 10 SIGNA for TRT` and `/staking 1000 TRT`. The actual calculators use fixed demonstration pools. Quotes, block heights and network fees are examples. Pool links are not live data sources.
7. Switch to Discord. Use `!help here`, `!terms`, `!invite` and `!rain 30 SIGNA 100`. The local activity list starts with Luca and Alex. Simulator actions such as deposits and advancing time do not count as chat activity. **Gast** starts at zero and can receive a simulated welcome tip once. Other funded accounts start with 1,000 SIGNA and 2,000 TRT.

## Discord operator

Select **Admin** and **Privatchat**. Try `!total`, `!userbal 1`, `!topusers SIGNA 3`, `!give 1 10 SIGNA`, `!height`, `!excess`, `!excessfix` and `!bot !balance`. Discord IDs are Mia 1, Luca 2, Alex 3, Admin 4, Gast 5 and Harvey 9. Telegram IDs use the prefix `t.`.

`!dump` offers a ZIP containing an SQL script of this session only. `!shutdown` stops just this demo session. Use **Zurücksetzen** to start over. No real server process or production database is affected.

## Scope and tests

The adapter simulates users, mentions, clicks, chat permissions and delivery. It does not reproduce platform outages, moderation bots, live chain confirmations, real withdrawal validation, monitoring, email or external AI. Use a separate staging bot for integration checks.

Run `./gradlew :simulator:test` or `.\gradlew.bat :simulator:test`. The report is in `simulator/build/reports/tests/test/index.html`. The simulator project is excluded from the production bot JAR.
