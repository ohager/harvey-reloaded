# Harvey

A tipping bot for the Signum community on Discord and Telegram. It holds the coins of its users in a hot wallet.

## Run it locally

Needs Java 21.

```bash
cp config-sample.properties config.properties   # and fill it in
./gradlew shadowJar
java -jar build/libs/harvey.jar
```

`config.properties` and the database `db/` are read from the current folder. `./gradlew test` runs the tests.

### Try a branch with the staging bot

`deploy/staging.sh` runs any branch in a worktree of its own, next to this folder in `harvey-reloaded-staging/`:

```bash
deploy/staging.sh feat/joke              # create or update the worktree, build and start it
deploy/staging.sh --fresh-db feat/joke   # with a new copy of the database
deploy/staging.sh rm feat/joke           # remove the worktree and its database
```

It uses your `config.properties`, which must have the token of a test bot and testnet nodes, and copies the database from `db/`. It uses the last commit of the branch, not your uncommitted changes. It refuses to start with a mainnet node.

## Telegram

Harvey can also run on Telegram, next to Discord and with the same wallet. Users have separate balances on both.

1. Write to [@BotFather](https://t.me/BotFather), send `/newbot` and choose a name.
2. Set `t.username` and `t.token` in `config.properties`, optionally `t.admin`, and restart Harvey.
3. Send `/setcommands` to @BotFather and paste this list:

```
help - what I can do
bal - your balances
deposit - how to deposit, like /deposit TRT
withdraw - to your own wallet, like /withdraw ADDRESS 10 SIGNA
tip - reply to a message with /tip 10 TRT
drop - for the first who click, like /drop 100 TRT 5
honour - reply to a message with /honour for the great guide
history - your latest transactions
ask - questions about Signum and Harvey
joke - try /joke de mining, reply with /joke auto or see /joke help
roastme - a personal roast for yourself, like /roastme de
swap - token prices
staking - what staking brings
fees - withdrawal fees
terms - my terms and conditions
```

Leave the privacy mode of the bot on, then it only sees commands and answers to its own messages. If there are several bots in a group, Telegram may deliver only commands like `/tip@YourHarveyBot`, which is what the command menu inserts. `!rain`, welcome tips and the admin commands are only on Discord.

Admins with the right **Remain Anonymous** can only use commands like `/ask` or `/joke` in the group, because Telegram does not tell who they are.

Users have to press **Start** in the private chat once, before Harvey can write to them. To tip, reply to a message of the user. `/tip 10 TRT @name` works if Harvey has seen this user before.

For `/honour`, Harvey has to be an admin of the group, otherwise he does not see the messages he has to count. He needs no special rights for that, and stores only how many there are.

## Honour people

With `!honour @user for the great guide` people praise each other. If 5 others confirm it with the button, the person gets 1 HONOUR and a role on Discord, and Harvey celebrates it with a new message. If `ai.textModel` is set, the model writes some words about the reason. The picture is `src/main/resources/honour.gif`. All limits are in `config-sample.properties`. Without a token and a role it works too.

**The token**, only given in `mainServer` and `t.mainGroup`:

1. Create a token on the Signum blockchain, with 0 decimals. Best do it with the account of Harvey, and make it mintable.
2. Add it to `SIGNUM.tokens`, like `HONOUR:1234567890`, and restart Harvey. That setting replaces the whole list, so keep the other tokens in it.
3. If the account of Harvey created the token, he uses everything it issued as his stock, also what you mint later. Nothing else to do, so don't use `!excessfix` right after minting, that would count it twice. `!give` refuses this token, but can take some with a negative amount to correct mistakes.
4. If another account created it, send a stock to Harvey, but only after step 2: write `!bot !deposit HONOUR` to him as the admin and follow the instructions. Tokens that arrive earlier are not credited.

Harvey tells the operator if fewer than 20 are left. If the stock is empty, honours still count but bring no token.

**The role**:

1. Create a role without any permissions on the main Discord server, and set its ID as `honour.role`.
2. Give the role of Harvey the permission **Manage Roles**, and move it above the new role. The invite link in the sample config does not include this permission.

Harvey counts messages from the first start of this version on, so nobody can honour in the first days. On Telegram everybody starts at zero, because it does not tell when somebody joined. It also does not tell the age of an account. Harvey estimates it from known IDs in `src/main/resources/telegram-ids.txt`, which needs newer ones now and then.

## Make a release

On GitHub: **Actions > Release > Run workflow**, and enter a version like `v1.0.0`. Or push a tag:

```bash
git tag v1.0.0 && git push origin v1.0.0
```

The workflow runs the tests, builds `harvey.jar` and publishes it as a GitHub release.

## Install it on a server

For a Linux server with systemd. An installed Java 21 or newer is used, otherwise it is installed on Ubuntu 22.04 or newer and Debian 13 or newer.

**1. Only while this repository is private: create a token.** On GitHub: Settings > Developer settings > Personal access tokens > Fine-grained tokens. Choose only this repository, and only the permission **Contents: Read-only**. It expires, so note the date: updates stop working then, but Harvey keeps running.

**2. Copy the script to the server and install Harvey**. It asks for the token if one is needed:

```bash
scp deploy/harvey.sh you@server:
ssh -t you@server sudo bash harvey.sh install
```

**3. Stop every other Harvey that uses the same wallet or bot token.** Two of them would credit each deposit twice.

**4. Copy the settings and the database**, if you are moving. Stop Harvey before copying, otherwise the database can be damaged:

```bash
ssh you@server mkdir -m 700 harvey-move
scp -r config.properties db you@server:harvey-move/
ssh -t you@server 'sudo cp -r harvey-move/* /var/lib/harvey/ && rm -r harvey-move'
```

For a new bot, edit `/var/lib/harvey/config.properties` on the server instead.

**5. Start it:** `sudo harvey start`

If a Signum node runs on the same server, use it with `SIGNUM.node=http://localhost:8125`. After changing the Java of the server, stop Harvey and run `sudo harvey install` again.

## Run it on the server

| Command | What it does |
|---|---|
| `sudo harvey update` | installs the latest release. Goes back to the old version if the new one does not start |
| `sudo harvey update v1.2.3` | installs a certain version |
| `sudo harvey rollback` | goes back to the version before the last update |
| `sudo harvey status` / `logs` | version and state / follows the log |
| `sudo harvey start` / `stop` / `restart` | controls the service |
| `sudo harvey backup` | backs up the database, Harvey stops for a moment |

Harvey starts with the server, and again 30 seconds after a crash. After `!shutdown` on Discord it stays off until `sudo harvey start`.

Each update backs up the database first. The last 10 backups are in `/var/backups/harvey`, on the same server, so copy them somewhere else regularly. Going back to an old version never restores the database, because coins may have been sent since the backup.

| Path | Content |
|---|---|
| `/var/lib/harvey` | `config.properties` and `db/`, only readable for Harvey and root |
| `/opt/harvey` | the installed versions |
| `/etc/harvey/github-token` | the GitHub token, if one is needed. Replace its content when the token has expired |
| `/etc/harvey/harvey.env` | optional, for example `JAVA_TOOL_OPTIONS=-Xmx512m` |

## Jokes

Use `/joke [language] [topic]` on Telegram or `!joke [language] [topic]` on Discord. English is the default. Topics are `mining`, `trading`, `smart`, `blockchain`, `harvey`, `insider` and `roast` (community jokes). Personal roasts require `/roastme` or `!roastme` and address only the caller. Everyone in the channel can see the response.

### Try it in chat

| Telegram | Discord | Result |
| --- | --- | --- |
| `/joke` | `!joke` | A random English joke from the six regular topics |
| `/joke fr` | `!joke fr` | A random French joke |
| `/joke de smart` | `!joke de smart` | A German smart contract joke |
| `/joke auto` | `!joke auto` | An English joke about the message you reply to |
| `/joke es auto SmartC compiler` | `!joke es auto SmartC compiler` | A Spanish smart contract joke based on the supplied words |
| `/joke roast` | `!joke roast` | A joke about the community |
| `/roastme de` | `!roastme de` | A German roast addressed to you, even when replying to someone else |
| `/joke help` | `!joke help` | Syntax and topics |
| `/ask jokes` | `!ask jokes` | A short guide in the bundled FAQ |

### Language codes

Put the language before the topic or `auto`. The language selects the answer. Harvey does not infer it from the chat.

| Code | Language | Code | Language | Code | Language |
| --- | --- | --- | --- | --- | --- |
| `en` | English (default) | `de` | German | `es` | Spanish |
| `fr` | French | `hi` | Hindi | `id` | Indonesian |
| `it` | Italian | `ja` | Japanese | `ko` | Korean |
| `nl` | Dutch | `pl` | Polish | `pt` | Portuguese |
| `ro` | Romanian | `ru` | Russian | `tr` | Turkish |
| `uk` | Ukrainian | `vi` | Vietnamese | `yue` | Cantonese |
| `zh` | Chinese | | | | |

### How automatic selection works

Use **Reply** on a text message such as “Two more hard drives for my mining pool” and send `/joke auto`. Harvey picks a mining joke. Text after `auto` takes precedence over the quoted message. Harvey reads no earlier chat history. Each distinct match counts once. SIGNA scores one point, other single words score two and multi-word phrases score three. Storage sizes such as 10TB, 2x18TB, 18TB+ and 1PB count as mining keywords. If the text is unavailable or no keyword matches, Harvey draws a regular joke. All matching runs locally. A roast keyword can select a community roast, but only `/roastme` or `!roastme` can trigger a personal one.

### Repeat protection

Harvey remembers the last 30 distinct jokes per chat or channel, shared by all participants, languages and joke commands. Switching languages does not bypass the history. If every joke in the requested topic is still in the history, Harvey reuses the least recently told one from that topic. For example, the 20 insider jokes can all appear before the first one repeats.

History stays in memory for up to 2,048 chats. The least recently used chat drops out when the limit is exceeded. Restarting Harvey clears all joke history.

### Maintaining the joke files

Harvey checks all 19 keyword lists together, regardless of the requested joke language. For example, replying to “Necesito más discos duros” with `/joke de auto` produces a German mining joke. In `src/main/resources/jokes/keywords/`, edit `common.txt` for shared terms or the language file for local expressions. Keep one line per topic and separate words or phrases with commas. The order in `common.txt` breaks ties. The longest match at a given position wins within each topic. Restart Harvey after editing the lists.

In `src/main/resources/jokes`, add each joke under its main topic in every language file, in the same order as in `en.txt`. Use one line per joke and each heading once. Keep community jokes in `[roast]` and personal ones in `[roastme]`. Neither section is included in random draws. Update the section counts and total in `JokesTest` when adding jokes.

## License

[Apache License 2.0](LICENSE). Harvey was created by [jjos2372](https://github.com/jjos2372) and is maintained by [ohager](https://github.com/ohager).

Harvey holds the coins of other people. If you run your own, you are responsible for them.
