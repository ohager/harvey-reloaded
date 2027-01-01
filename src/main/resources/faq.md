Questions and answers for !ask. Copy this file and set faq.file in the config to use your own.

    # Group               starts a group in the overview. Each group and question starts with an emoji
    ## topic: Question    starts an entry, "!ask topic" shows it directly
    = description         what the topic is about, in English. It is not shown, only used for Clef (see the config)
    ? other questions     separated by commas, in any language. They are not shown, more of them make the search better
    ### de: Question      starts a translation. With any translation, the entry is shown as it is and never rewritten by AI.
                          Use that for everything about money and safety
    ---                   what follows is only shown for "!ask topic more". Repeat the important warnings in the short text
    ***                   starts another version of the answer, one of them is shown at random. Repeat the warnings in each
    + topic, topic        related entries
    {name}                is replaced with the current setting

# 👋 Start

## new: 👋 New here?
= what Harvey is and can do, first steps for beginners
? what is this, who are you, what can harvey do, how does this bot work, i am new here, how to begin, getting started, first steps, beginner, newbie, explain harvey
? neu hier, ich bin neu, was ist das, was kann harvey, was macht der bot, wie funktioniert harvey, wie fange ich an, erste schritte, anleitung, erklärung, harvey erklären, anfänger, was kann ich hier tun
**Signum** is a green blockchain, running since 2014, and SIGNA is its coin. **I'm Harvey**, I keep a small balance for you so that you can tip others right here in the chat.

1. Get a wallet for your own coins: `!ask wallets`
2. Get some SIGNA: `!ask exchanges`, or be nice and wait for a tip
3. Send me a little with `!deposit` and tip someone: `!tip 10 SIGNA @user`
+ special, wallets, tip, safe

# 🌱 Signum

## special: 🌱 What makes Signum special?
= what the Signum blockchain is, its advantages, technology and history, comparison with other coins
? what is signum, why signum, tell me about signa, advantages, difference to bitcoin or ethereum, green sustainable blockchain, history, burst burstcoin, technology, instead of other coins, since when does it exist
? was ist signum, warum signum, was macht signum besonders, vorteile, unterschied zu bitcoin oder ethereum, nachhaltig, umweltfreundlich, geschichte, technologie, speziell, seit wann, statt anderer coins
**Not just a coin, but a complete blockchain platform**, secured by disk space instead of huge amounts of electricity.

- **Green:** needs less than 0.002 % of Bitcoin's energy, says the project
- **Open:** everybody can mine, a normal PC is enough
- **Cheap:** a payment costs from 0.01 SIGNA
- **Built in:** tokens, messages, aliases and recurring payments
- **Proven:** running since 2014

To be honest, we are also small, not well known, and only on a few exchanges.
---
**Signum is not just a coin, it is a complete blockchain platform** for payments, tokens and apps. And it is secured by disk space instead of huge amounts of electricity.

- **Really green:** mining only reads a tiny part of the hard disks every few minutes. The project says that the network needs less than 0.002 % of Bitcoin's energy
- **Everybody can mine:** a normal PC or a Raspberry Pi is enough, no expensive special hardware. Committing SIGNA increases your chances (Proof of Commitment, PoC+)
- **Cheap and predictable:** a payment costs from 0.01 SIGNA, and there are no gas prices that go through the roof
- **A lot is built in**, without any smart contract: your own tokens, public or encrypted messages, aliases (named data packets that you own, can update and sell) and recurring payments. From tracing coffee beans to games, see `!ask ideas`
- **Smart contracts that wake up by themselves:** they can start at a certain block, nobody has to trigger them. By its own account, Signum was the first public blockchain with Turing-complete smart contracts
- **One transaction, many receivers:** up to 1.2 million token holders can be paid in a single block
- **Long history:** running since 2014, first as Burstcoin
- **Community:** nobody owns it, and there is no company with deep pockets behind it

**To be honest:** that also means we are small, not well known, and only on a few exchanges. If you like technology more than hype, you are right here.

More: <https://signum.network> and <https://docs.signum.network/signum>
+ ideas, tokenomics, aliases, mining

## ideas: 💡 What can I use Signum for?
= use cases, fields of application and inspiration: tracking, tracing, supply chains, certificates, gaming, loyalty programs, tickets, shops, machines. Not how to develop them
? use cases of signum, real world applications, tracking, tracing, supply chain, proof of origin, certificates, notarize a document, gaming, loyalty points, tickets, membership, inspiration, more than a coin, platform
? anwendungsfälle von signum, einsatzgebiete, rückverfolgung, lieferkette, herkunftsnachweis, zertifikate, dokumente beglaubigen, spiele, treuepunkte, eintrittskarten, mitgliedschaft, inspiration, mehr als eine coin, plattform
**More than you think.** Tokens, messages, aliases and recurring payments are built in, so many ideas work without a smart contract.

- **Tracking:** scan a QR code and see the whole journey of a product
- **Proof:** show that a document existed and was not changed
- **Gaming:** items that really belong to the players
- **Clubs and shops:** memberships, tickets and loyalty points
- **Machines:** devices and programs that pay each other tiny amounts

What would you build? Tell us here!
---
**More than you think, because Signum is a platform and not just a coin.** Tokens, messages, aliases and recurring payments are part of the blockchain itself, so many ideas work without a single smart contract.

- **Tracking and tracing:** every step of a product, from the harvest to the shop, becomes a message on the blockchain. Customers scan a QR code and see the whole journey, and nobody can change it afterwards
- **Proof:** store the fingerprint of a contract, diploma, photo or measurement. It proves that the file existed and was not changed, without showing it to anybody
- **Gaming:** items and in-game money that really belong to the players, and tournaments or lotteries that start each round by themselves. With a block every 4 minutes it fits turn-based games, rewards and trading better than fast action
- **Clubs, shops and events:** memberships, tickets and loyalty points as tokens, subscriptions as recurring payments. A small smart contract can hold the money in deals between strangers until both sides are happy
- **Machines and AI agents:** sensors that sign their data, and programs that pay each other tiny amounts
- **Names and living data:** aliases work like NFTs that you can update: a domain, a profile, or a game character that levels up and can be sold. See `!ask aliases`
- **Token economies:** pay thousands of holders with one transaction, see `!ask tokenomics`

**Now combine them:** a coffee roaster puts a QR code on every bag that shows where the beans come from. Buyers collect loyalty tokens, and once a month all holders get a little thank-you in SIGNA. All of that is already built in.

What would you build? Tell us here, and `!ask build` shows you the tools.
+ tokenomics, aliases, build

## tokenomics: 🪙 What can I do with tokens?
= designing a token and its economy: creating your own token, supply, minting, burning, paying holders, dividends, treasury, trading. Not swapping existing tokens
? create my own token, issue a token, launch a coin, tokenomics, token economy, dividends, pay all holders, distribution to holders, airdrop to holders, mint, burn, treasury, supply, cashback, cost of a token
? eigenen token erstellen, token herausgeben, eigene coin, token ökonomie, dividende, ausschüttung an halter, alle halter bezahlen, verbrennen, menge erhöhen, was kostet ein token
**Build a whole economy, without writing a smart contract.**

- **Your own token:** one transaction for 150 SIGNA
- **Pay all holders:** a single transaction shares SIGNA or any token
- **Mint and burn:** you decide about the supply
- **Trading:** everybody can trade your token for SIGNA right away

⚠️ Promising holders a profit can be regulated by law, so check that first.
---
**Build a whole economy, without writing a smart contract.** On many other blockchains you need contracts for this, on Signum it is built in:

- **Your own token in minutes:** one transaction for 150 SIGNA. You decide whether the supply is fixed, or whether you can mint more later
- **Pay all holders at once:** a single transaction shares SIGNA or any token among all holders, in proportion to what they hold. That works for up to 1.2 million holders in a block, for a tiny fee per holder
- **Treasury accounts:** reserves that are visible to everybody, but do not count as circulating supply
- **Burn:** make a token scarcer, for example a little with every use
- **A market from the first minute:** everybody can trade your token for SIGNA on the blockchain, and liquidity pools are on [SignumSwap](https://www.signumswap.com)
- **Autopilot:** smart contracts can hold, mint and distribute tokens at fixed times. Standard contracts for staking and liquidity pools already exist
- **Cashback:** run the node for your app yourself, enter your account in its settings, and get back 25 % of the fees of the transactions that are created there

**Some food for thought:** a game that pays its best players from the treasury every week. A band that shares its income with its fans. Loyalty points that become scarcer with every coffee. An energy cooperative that pays its members automatically.

Promising holders a profit can be regulated by law, so check that first. Ready? `!ask build`
+ ideas, build, staking, swap

## aliases: 🏷️ What are aliases?
= aliases and the Signum Name System (SNS): names and domains on the blockchain, updatable data packets that can be transferred and sold
? alias, aliases, signum name system, sns, blockchain domain, register a name, domain name, tld, updatable nft, buy an alias, sell my alias, transfer an alias, what does an alias cost
? alias, aliase, namen registrieren, eigene domain, domain auf der blockchain, name statt adresse, veränderbares nft, alias kaufen, alias verkaufen, alias übertragen, was kostet ein alias
A unique name on the blockchain that belongs to you and holds data. Think of an NFT that you can update.

- **Content:** an address, a link or a profile, for example
- **Yours:** change it, give it away or sell it
- **Domains:** names like `.signum`, see the [Signum Name System](https://sns.signum.network/)
- **Cost:** 0.2 SIGNA, then 12.5 SIGNA every 3 months

⚠️ If your balance is too low for the renewal, the alias is deleted and anybody can take the name.
---
**An alias is much more than a readable name.** It is a small data packet on the blockchain with a unique name, and it belongs to you. Think of it as an NFT that you can update:

- **Your content:** up to 1,000 characters, for example an address, a link, a profile or the data of your app. Everybody can read it, only the owner can change it
- **Updatable:** change the content whenever you like, the name stays the same
- **Transferable:** give it away or sell it, publicly or to one certain account. No smart contract needed. You can buy aliases on the [marketplace of SignumSwap](https://www.signumswap.com/alias/marketplace)
- **Name spaces:** `.signum` is the default, and there are others like `.crypto`, `.nft` or `.web3`. You can even create your own ending for at least 100,000 SIGNA, which are burned. The renewals of all names with your ending then go to you

**See it live:** the [Signum Name System](https://sns.signum.network/) uses aliases as domains that lead to wallets and websites. The alias `nfts`, for example, points to SignumArt.

**What you could build with it:** a game character that levels up and is then sold. A product passport that changes hands together with the product. A membership card with a status. Settings for your app that you can change without touching the contract.

**What it costs:** 0.2 SIGNA to set it, and 12.5 SIGNA every 3 months to keep it. If the balance is too low for the renewal, the alias is deleted and anybody can take the name. Did you get an alias from somebody? Update it once, so that the renewal moves to your account.
+ nft, ideas, build

## wallets: 👛 Which wallets are there?
= apps and programs to keep your own SIGNA, creating an account, passphrase
? which wallet should i use, wallet download, mobile app for android or iphone ios, browser extension, desktop wallet, create an account, where to store signa, phoenix, xt wallet, classic wallet, wallet for beginners
? welche wallet, wallet herunterladen, app für handy android iphone, browser erweiterung, wallet erstellen, konto anlegen, wo bewahre ich signa auf, geldbörse, brieftasche
- **Browser:** XT Wallet for [Chrome](https://chromewebstore.google.com/detail/signum-xt-wallet/kdgponmicjmjiejhifbjgembdcaclcib) or [Firefox](https://addons.mozilla.org/en-US/firefox/addon/signum-xt-wallet/)
- **Phone:** Signum Mobile Wallet V2 for [iPhone](https://apps.apple.com/us/app/signum-mobile-wallet-v2/id6761561116) or [Android](https://play.google.com/store/apps/details?id=com.signum.mobile.wallet)
- **With your own node:** Neo Classic Wallet by deleterium, comes with the Signum node software
- **[Phoenix](https://phoenix-wallet.rocks/):** for the desktop, but end of life. Better start with another one

Overview: <https://signum.network/wallet>

⚠️ **Write down your passphrase and never share it.** Nobody can restore it, and nobody from Signum will ask for it.
### de: 👛 Welche Wallets gibt es?
- **Browser:** XT Wallet for [Chrome](https://chromewebstore.google.com/detail/signum-xt-wallet/kdgponmicjmjiejhifbjgembdcaclcib) or [Firefox](https://addons.mozilla.org/en-US/firefox/addon/signum-xt-wallet/)
- **Handy:** Signum Mobile Wallet V2 for [iPhone](https://apps.apple.com/us/app/signum-mobile-wallet-v2/id6761561116) or [Android](https://play.google.com/store/apps/details?id=com.signum.mobile.wallet)
- **Mit eigenem Node:** Neo Classic Wallet von deleterium, kommt mit der Signum-Node-Software
- **[Phoenix](https://phoenix-wallet.rocks/):** für den Desktop, wird aber nicht mehr weiterentwickelt. Fang besser mit einer anderen an

Übersicht: <https://signum.network/wallet>

⚠️ **Schreib deine Passphrase auf und gib sie niemals weiter.** Niemand kann sie wiederherstellen, und niemand von Signum wird dich danach fragen.
+ exchanges, deposit, safe

## exchanges: 🏦 Where can I buy or trade SIGNA?
= buying and selling SIGNA for money or other coins, listings, former exchanges that closed or delisted SIGNA
? buy signa, sell signa, which exchanges, where to trade, trading, listed on, market, azbit, superex, poloniex, bittrex, bitmart, why were we delisted
? signa kaufen, signa verkaufen, wo kann ich traden, welche börsen, börse, handeln, wo gelistet, warum delisted
[Azbit](https://azbit.com) and [SuperEx](https://www.superex.com). Current list: <https://signum.network/exchanges>

**We have been on bigger ones, and it hurt:**
- **Poloniex** delisted us
- **Bittrex** went bankrupt (Chapter 11)
- **BitMart** is shutting down

That cost the community several ten thousand dollars.

⚠️ Don't leave your coins on an exchange, withdraw them to your own wallet. This is no recommendation to buy anything.
+ binance, swap, wallets

## binance: 🚀 When Binance?
= listing on Binance, Coinbase or another big exchange
? when binance, wen binance, binance listing, get listed on binance, when coinbase, when kraken, big exchange listing, why not on binance
? wann binance, wann kommt binance, binance listung, wann coinbase, große börse, warum nicht auf binance
Right after they accept tips as a listing fee. 😄

Big exchanges cost big money, and we are a community coin: no VC, no marketing department, just us and a bot called Harvey. We have already burned enough money on listings, see `!ask exchanges`.

What really gets us there are **killer apps** that people want to use. Got an idea? Try `!ask build`. You build it, and Binance can ask us "when Signum?"
***
The meeting went like this:

- **Binance:** "What is your marketing budget?"
- **We:** "A bot."
- **Binance:** "And your investors?"
- **We:** "They mine on old hard disks."
- **Binance:** "We'll call you."

We are still waiting by the phone. Until then, `!ask exchanges` shows where SIGNA is traded. And **killer apps** would make them call back faster, see `!ask build`.
***
My calendar says: right after the next block. If not that one, then the one after it. A new one comes about every 4 minutes, so please keep refreshing.

The honest version: big listings cost more than our community has, and listings alone never made a project great. **Apps that people love** do. Build one with `!ask build`, and let them ask for us.
### de: 🚀 Wann kommt Binance?
Sobald sie Trinkgeld als Listing-Gebühr akzeptieren. 😄

Große Börsen kosten großes Geld, und wir sind ein Community-Coin: keine Investoren, keine Marketingabteilung, nur wir und ein Bot namens Harvey. Für Listings haben wir schon genug Geld verbrannt, siehe `!ask exchanges`.

Was uns wirklich dorthin bringt, sind **Killer-Apps**, die Leute benutzen wollen. Du hast eine Idee? Probier `!ask build`. Du baust sie, und dann kann Binance uns fragen: „Wann Signum?“
***
Das Gespräch lief ungefähr so:

- **Binance:** „Wie hoch ist euer Marketingbudget?“
- **Wir:** „Ein Bot.“
- **Binance:** „Und eure Investoren?“
- **Wir:** „Die minen auf alten Festplatten.“
- **Binance:** „Wir rufen euch an.“

Wir sitzen immer noch neben dem Telefon. Bis dahin zeigt `!ask exchanges`, wo SIGNA gehandelt wird. Und mit **Killer-Apps** rufen sie bestimmt schneller zurück, siehe `!ask build`.
***
In meinem Kalender steht: direkt nach dem nächsten Block. Wenn nicht nach dem, dann nach dem danach. Ungefähr alle 4 Minuten kommt ein neuer, also immer schön aktualisieren.

Die ehrliche Version: Große Listings kosten mehr, als unsere Community hat, und ein Listing allein hat noch kein Projekt groß gemacht. **Apps, die Leute lieben,** schon. Bau eine mit `!ask build`, dann fragen sie nach uns.
+ moon, build, exchanges

## moon: 🌙 When moon?
= when the price of SIGNA rises, moon, pump, price predictions, why the price is low. Not the prices of tokens
? when moon, wen moon, to the moon, mooning, when pump, pump it, price prediction, price of signa, why is the price so low, will signa go up, when does the price rise, when bull run, all time high ath, number go up
? wann mond, zum mond, wann pump, wann steigt der kurs, kursprognose, warum ist der preis so niedrig, wird signa steigen, wann geht es hoch, wann bullenmarkt, signa kurs
Let me check with mission control:

- **Rocket:** built. It runs on hard disks, so no loud engines
- **Fuel:** mostly coffee and community spirit
- **Launch date:** somewhere between "soon" and "when it's ready"
- **Crew:** still boarding, and you are blocking the door

To be honest, nobody knows where the price goes, and I'm a tipping bot, not an oracle. Whoever promises you a moon date wants to sell you the ticket.

What helps more than asking: use it, tip someone, or build something with `!ask build`
***
I looked it up. The moon is up there, SIGNA is down here, and in between is a lot of space for patience.

**Today's forecast:** sideways, with a chance of memes. Tomorrow: the same, but with more coffee.

Nobody knows where the price goes, not even the person with the 14 colorful lines in the chart. If you want to make a difference, build something that people use: `!ask build`
***
🎱 I shook my magic 8-ball for you:

1. "Ask again later"
2. "Reply hazy, too many charts"
3. "Have you tried building something?"

I like the third one, see `!ask build`. Nobody knows the real answer, and I don't make price predictions. I once predicted that a user would say thanks for a tip, and even that went wrong.
### de: 🌙 Wann Mond?
Ich frage kurz bei der Bodenstation nach:

- **Rakete:** steht bereit. Sie läuft mit Festplatten, also ganz ohne Triebwerkslärm
- **Treibstoff:** hauptsächlich Kaffee und Gemeinschaftsgeist
- **Starttermin:** irgendwo zwischen „bald“ und „wenn sie fertig ist“
- **Crew:** steigt noch ein, und du stehst in der Tür

Mal ehrlich: Niemand weiß, wohin der Kurs geht, und ich bin ein Trinkgeld-Bot, kein Orakel. Wer dir ein Datum für den Mond verspricht, will dir das Ticket verkaufen.

Was mehr hilft als fragen: benutzen, Trinkgeld geben oder etwas bauen, siehe `!ask build`
***
Ich habe nachgesehen. Der Mond ist da oben, SIGNA ist hier unten, und dazwischen ist sehr viel Platz für Geduld.

**Die Vorhersage für heute:** seitwärts, vereinzelt Memes. Morgen genauso, nur mit mehr Kaffee.

Niemand weiß, wohin der Kurs geht, auch nicht die Person mit den 14 bunten Linien im Chart. Wenn du etwas bewegen willst, bau etwas, das Leute benutzen: `!ask build`
***
🎱 Ich habe meine magische Kugel für dich geschüttelt:

1. „Frag später noch einmal“
2. „Unklar, zu viele Charts“
3. „Hast du schon mal versucht, etwas zu bauen?“

Die dritte gefällt mir, siehe `!ask build`. Die echte Antwort? Niemand weiß sie, und Kursprognosen mache ich nicht. Ich habe mal vorhergesagt, dass sich jemand für ein Trinkgeld bedankt, und selbst das ging schief.
+ lambo, binance, build

## lambo: 🏎️ When Lambo?
= getting rich with SIGNA, Lamborghini, becoming a millionaire
? when lambo, wen lambo, lamborghini, will i get rich, how to get rich, become a millionaire, financial freedom, quit my job, retire early
? wann lambo, lamborghini, wann werde ich reich, wie werde ich reich, millionär werden, finanzielle freiheit, job kündigen, früher in rente
Good news: your Lambo is ready. It is 1:64 scale and fits in your pocket.

For the big one, here is my plan:
1. Collect tips
2. ???
3. Lambo

I'm stuck at step 2, so please keep your job for now. And the trunk is far too small for mining disks anyway.

⚠️ Seriously: never put in money that you can't afford to lose.
***
I asked the dealer whether they accept tips from a bot. They asked me to leave the showroom.

What your balance is probably good for today:
- **Tires:** no
- **Key ring:** maybe
- **Making somebody's day with a tip:** absolutely

⚠️ Seriously: never put in money that you can't afford to lose.
***
Have you thought about a bicycle? It is **green** like our blockchain, needs hardly any energy, and you always find a parking spot. You can even paint a bull on it.

If you still want the Lambo: work, patience and luck, in that order. I can only offer tips. 😄

⚠️ Seriously: never put in money that you can't afford to lose.
### de: 🏎️ Wann Lambo?
Gute Nachricht: Dein Lambo ist fertig. Maßstab 1:64, passt in jede Hosentasche.

Für den großen habe ich diesen Plan:
1. Trinkgeld sammeln
2. ???
3. Lambo

Ich hänge bei Schritt 2 fest, also behalte deinen Job lieber noch. Und für Mining-Festplatten ist der Kofferraum sowieso viel zu klein.

⚠️ Im Ernst: Steck nie Geld hinein, dessen Verlust du dir nicht leisten kannst.
***
Ich habe beim Händler gefragt, ob er Trinkgeld von einem Bot annimmt. Er hat mich gebeten, den Verkaufsraum zu verlassen.

Wofür dein Guthaben heute vermutlich reicht:
- **Reifen:** nein
- **Schlüsselanhänger:** vielleicht
- **Jemandem mit einem Trinkgeld den Tag verschönern:** auf jeden Fall

⚠️ Im Ernst: Steck nie Geld hinein, dessen Verlust du dir nicht leisten kannst.
***
Hast du schon mal über ein Fahrrad nachgedacht? Es ist **grün** wie unsere Blockchain, braucht kaum Energie, und einen Parkplatz findest du auch immer. Du kannst sogar einen Stier draufmalen.

Falls es doch der Lambo sein soll: Arbeit, Geduld und Glück, in dieser Reihenfolge. Ich kann nur Trinkgeld anbieten. 😄

⚠️ Im Ernst: Steck nie Geld hinein, dessen Verlust du dir nicht leisten kannst.
+ moon, mining, tip

## dead: 🧟 Is Signum dead?
= whether the project is dead, abandoned or still alive
? is signum dead, dead project, dead coin, is this project still alive, abandoned, is anybody still here, still active, rip signum
? ist signum tot, totes projekt, toter coin, lebt das projekt noch, eingeschlafen, ist hier noch jemand, noch aktiv
If so, nobody told the blockchain. It has been running since 2014 and still makes a new block about every 4 minutes. That is a pretty good pulse.

We are small, we are stubborn, and we have outlived a few exchanges that were much bigger than us, see `!ask exchanges`.

Not convinced? Say hello here. If somebody answers, we are alive. If only I answer, please try again after breakfast.
***
**Medical report**

- **Patient:** Signum, born in 2014
- **Pulse:** one block about every 4 minutes
- **Diet:** hard disks, very little electricity
- **Diagnosis:** stubborn, no cure known

The patient is up and asks what you would like to build, see `!ask build`.
***
We have been declared dead so often that we could sell tickets for it, as tokens of course: `!ask tokenomics`

Quiet is not dead. Some of us just prefer writing code to writing in capital letters. Since 2014, the blocks keep coming, with or without hype.
### de: 🧟 Ist Signum tot?
Falls ja, hat es der Blockchain niemand gesagt. Sie läuft seit 2014 und macht immer noch ungefähr alle 4 Minuten einen neuen Block. Das ist ein ziemlich guter Puls.

Wir sind klein, wir sind stur, und wir haben schon ein paar Börsen überlebt, die viel größer waren als wir, siehe `!ask exchanges`.

Nicht überzeugt? Sag hier mal Hallo. Wenn jemand antwortet, leben wir. Wenn nur ich antworte, versuch es bitte nach dem Frühstück noch einmal.
***
**Ärztlicher Bericht**

- **Patient:** Signum, geboren 2014
- **Puls:** ungefähr alle 4 Minuten ein Block
- **Ernährung:** Festplatten, sehr wenig Strom
- **Diagnose:** stur, unheilbar

Der Patient ist wach und fragt, was du gern bauen möchtest, siehe `!ask build`.
***
Wir wurden schon so oft für tot erklärt, dass wir Eintrittskarten dafür verkaufen könnten, natürlich als Token: `!ask tokenomics`

Leise ist nicht tot. Manche von uns schreiben einfach lieber Code als Großbuchstaben. Seit 2014 kommt ein Block nach dem anderen, mit oder ohne Hype.
+ special, build

## swap: 🔄 How do I swap tokens?
= exchanging SIGNA and Signum tokens like TRT, token prices, SignumSwap
? swap tokens, exchange signa for trt, buy trt, sell tokens, convert, liquidity pool, token price, signumswap, trade tokens
? token tauschen, umtauschen, signa gegen trt, trt kaufen, token verkaufen, kurs, preis, liquiditätspool, swappen
On [SignumSwap](https://www.signumswap.com), with your own wallet. I don't swap for you, but I can show you:

- **The prices:** `!swap`
- **What you would get:** `!swap 10 SIGNA for TRT`
+ staking, wallets, exchanges

## staking: 🌾 How does staking work?
= locking tokens like TRT to earn rewards
? stake my tokens, staking rewards, interest, passive income, yield, earn, apy apr
? staken, staking belohnung, zinsen, rendite, passives einkommen, damit verdienen, lohnt sich staking
You lock tokens like TRT in a contract and get a share of what it pays, mostly in SIGNA. You do that with your own wallet on [SignumSwap](https://www.signumswap.com).

- **What the pools pay:** `!staking`
- **Your share:** `!staking 5000 TRT`

SIGNA itself is not staked, but miners can commit it: `!ask mining`

⚠️ Payouts are not guaranteed.
+ swap, mining

## mining: ⛏️ How can I mine?
= earning SIGNA with hard disk space, plotting, pools, commitment, hardware, energy
? start mining signa, miner, hard disk hdd, plotting plots, mining pool, commitment, hardware, energy, gpu, is mining profitable, block reward, disk space, join a pool to mine, how does plotting work, hard drives
? minen, wie kann ich minen, mining anfangen, festplatte, plotten, mining pool, welche hardware, stromverbrauch, lohnt sich mining
With free space on your hard disks, no special hardware needed.

1. Get a wallet: `!ask wallets`
2. Fill disk space with plot files, only once
3. Join a pool: [list of pools](https://docs.signum.network/signum/signum-pools-list)
4. Start the miner. It reads the plots for a moment with every block

- **Better chances:** commit SIGNA
- **Is it worth it?** See the [guide with a calculator](https://www.signum.network/hdd-mining)
- **All in one program:** [BTDEX](https://github.com/btdex/btdex) can plot, mine and trade
+ special, wallets

## nft: 🎨 What about NFTs?
= creating, buying and selling digital art and collectibles
? nfts, nft marketplace, digital art, collectibles, mint an nft, sell my art, signumart
? nft kaufen, nft erstellen, kunst verkaufen, sammeln, bilder, künstler
Yes, on [SignumArt](https://www.signumart.io): create, buy, sell and auction them. Each one is a smart contract on the blockchain.
+ aliases, wallets, build

## build: 🧰 How do I start building apps?
= ideas for apps, developer tools, APIs, SDKs, documentation, smart contracts, testnet, integrating Signum in websites
? i have an idea for an app, killer app, build on signum, develop, developer tools, programming, sdk, api, library, javascript typescript java, smart contracts, write a contract, testnet, documentation, create a dapp, how to code, hackathon, tools for writing dapps, test my contract, create a game, connect a website
? ich habe eine idee, idee für eine app, app bauen, apps entwickeln, entwickler, programmieren, werkzeuge, bibliothek, schnittstelle, smart contract schreiben, vertrag programmieren, dokumentation, testnetz, womit soll ich entwickeln, webseite verbinden, projekt umsetzen, spiel bauen
**Great, we need killer apps!** Pick your start:

- **Just try it:** [Signum Sandbox](https://github.com/signum-network/signum-sandbox), your own local blockchain
- **Web and mobile:** [SignumJS](https://github.com/signum-network/signumjs)
- **Java:** [SignumJ](https://github.com/signum-network/signumj). I'm built with it!
- **Smart contracts:** [SmartC Studio](https://smartc-studio.signum-network.dev) in the browser
- **Know-how:** [guides](https://docs.signum.network/signum)

Many ideas don't need a contract at all. Tell us about yours here, someone will help.
---
**Great, we need killer apps!** This is your toolbox:

**Try things out for free**
- [Signum Sandbox](https://github.com/signum-network/signum-sandbox): your own local blockchain with a UI, the easiest start
- [Testnet API](https://europe3.testnet.signum.network/api-doc) and [mainnet API](https://europe.signum.network/api-doc)

**Web and mobile apps**
- [SignumJS](https://github.com/signum-network/signumjs) for JavaScript and TypeScript ([docs](https://docs.signum.network/signum/signumjs)), also connects to the XT Wallet
- [XT Wallet demo app](https://github.com/signum-network/signum-xt-wallet-web-demo)

**Java**
- [SignumJ](https://github.com/signum-network/signumj). I'm built with it!

**Smart contracts**
- [SmartC Studio](https://smartc-studio.signum-network.dev): write and test contracts in the browser
- [SmartC](https://github.com/deleterium/SmartC): the compiler, for a language like C
- [SmartC Testbed](https://github.com/ohager/signum-smartc-testbed): automated tests
- [SmartC skill](https://github.com/ohager/signum-smartc-skill) for AI assistants

**Know-how:** [guides](https://docs.signum.network/signum), [standards (SIPs)](https://github.com/signum-network/SIPs)

Many ideas don't need a contract at all: tokens, messages and automatic payments are built in. Looking for inspiration? `!ask ideas` Tell us about your idea here, someone will help.
+ ideas, tokenomics, nft

# 🤖 Harvey

## deposit: 📥 How do I deposit?
= sending coins to Harvey to add them to the balance
? add funds, put coins into my harvey account, send signa to harvey, top up my balance, deposit address, load my balance, get coins into harvey
? wie zahle ich ein, einzahlen, einzahlung machen, guthaben aufladen, signa an harvey senden, adresse zum einzahlen, guthaben auf harvey bekommen
1. Send `!deposit`, or `!deposit TRT` for a token
2. I send you my address and your personal memo as a DM
3. Send the coins there, **always with the memo**. It tells me that they are yours

The minimum is {mindeposit} SIGNA, tokens have none.
### de: 📥 Wie zahle ich ein?
1. Schick mir `!deposit`, oder `!deposit TRT` für einen Token
2. Du bekommst meine Adresse und dein persönliches Memo als DM
3. Sende die Coins dorthin, **immer mit dem Memo**. Nur daran erkenne ich, dass sie dir gehören

Das Minimum sind {mindeposit} SIGNA, für Token gibt es keins.
+ waiting, memo

## waiting: ⏳ Where is my deposit?
= a deposit has not arrived yet or is pending, how long it takes, confirmations
? deposit not showing, deposit has not arrived, deposit still pending, how long does a deposit take, how many confirmations, balance not updated, sent an hour ago, still nothing
? wo ist meine einzahlung, einzahlung fehlt, einzahlung nicht angekommen, wie lange dauert die einzahlung, warum so lange, bestätigungen, noch nicht da
It needs {confirmations} confirmations, which is **about {minutes} minutes**. `!bal` shows what is still pending.

If it takes much longer, check that you added the memo from `!deposit`.
### de: ⏳ Wo bleibt meine Einzahlung?
Sie braucht {confirmations} Bestätigungen, das sind **ungefähr {minutes} Minuten**. `!bal` zeigt, was noch unterwegs ist.

Dauert es viel länger, prüf bitte, ob du das Memo von `!deposit` angegeben hast.
+ memo, help

## memo: 📝 I forgot the memo, what now?
= a deposit was sent without the memo or with a wrong one, refunds
? forgot the memo, wrong memo, missing message, sent without memo, lost my deposit, refund, get my coins back
? memo vergessen, ohne memo geschickt, falsches memo, nachricht vergessen, geld zurück, rückerstattung
- **SIGNA** come back after about 40 minutes, minus 0.1 SIGNA. That goes for a missing or wrong memo, and for deposits below {mindeposit} SIGNA
- **Tokens** are not sent back automatically, please contact {admin}

⚠️ **Never deposit from an exchange without the memo.** The refund goes to the address it came from, and the exchange may not credit it to you.
### de: 📝 Ich habe das Memo vergessen, was nun?
- **SIGNA** schicke ich nach ungefähr 40 Minuten zurück, abzüglich 0.1 SIGNA. Das gilt bei fehlendem oder falschem Memo, und für Einzahlungen unter {mindeposit} SIGNA
- **Token** gehen nicht automatisch zurück, wende dich dafür bitte an {admin}

⚠️ **Zahle nie von einer Börse ohne das Memo ein.** Die Rückzahlung geht an die Adresse, von der die Coins kamen, und die Börse schreibt sie dir vielleicht nicht gut.
+ waiting, help

## withdraw: 📤 How do I withdraw?
= sending coins from Harvey to your own wallet, getting everything out
? withdraw my coins, cash out, send coins from harvey to my wallet, transfer out, get my money out, payout, move everything to my wallet
? auszahlen, wie zahle ich aus, auszahlung, abheben, an meine wallet senden, geld abziehen, geld raus bekommen, auszahlen auf meine wallet
`!withdraw ADDRESS AMOUNT TICKER`

- **Example:** `!withdraw S-... 100 SIGNA`
- **Everything:** use the amount 0

⚠️ Check the address twice, a withdrawal cannot be undone.
### de: 📤 Wie zahle ich aus?
`!withdraw ADDRESS AMOUNT TICKER`

- **Beispiel:** `!withdraw S-... 100 SIGNA`
- **Alles auszahlen:** nimm den Betrag 0

⚠️ Prüf die Adresse lieber zweimal, eine Auszahlung lässt sich nicht rückgängig machen.
+ fees, wallets

## fees: 🧾 What does it cost?
= costs of tips, deposits and withdrawals
? how much are the fees, withdrawal fee, commission, is it free, charges, costs, cost of a withdrawal
? gebühren, was kostet das, kosten, wie hoch sind die gebühren, ist das kostenlos, was kostet eine auszahlung
- **Tips and deposits:** free
- **Withdrawals:** {withdrawfee} % plus the network fee, see `!fees`
### de: 🧾 Was kostet das?
- **Trinkgeld und Einzahlungen:** kostenlos
- **Auszahlungen:** {withdrawfee} % plus die Netzwerkgebühr, siehe `!fees`
+ withdraw

## tip: 💸 How do I tip someone?
= sending coins to one or several users in the chat
? send a tip, tip a friend, give coins to someone, pay another user, reward somebody, reward a nice person
? trinkgeld geben, jemandem coins schicken, wie tippe ich, freund etwas senden, nutzer belohnen, jemandem etwas spendieren
`!tip 10 SIGNA @user`

- **Several users:** mention them all, everyone gets the full amount
- **On Telegram:** reply to a message with `!tip 10 SIGNA`, that is the easiest way
- **No account needed:** the coins wait for them
+ rain, balance

## rain: 🌧️ What are rain and drop?
= sharing coins with the whole channel, giveaways, the drop button
? share coins with everyone, make it rain, giveaway, airdrop, drop button, what does drop do, give coins to the whole channel
? regen, regnen lassen, an alle verteilen, verlosen, verschenken, was ist ein drop, knopf
Two ways to share with many:

- **Drop:** `!drop 100 TRT 5` shows a button, and the first 5 who click get a share. What is left comes back after an hour
- **Rain, only on Discord:** `!rain 100 TRT` splits the amount among everybody who wrote in the channel recently
+ tip

## honour: 🏆 How do I honour someone?
= !honour: praise somebody who did something great, the HONOUR token, reputation, the role for honoured members
? honour someone, praise someone, how can i praise a member, say thank you, thank someone, appreciate, kudos, recognition, reputation, honor, honoured member role, most honoured
? jemanden ehren, ehrung, jemanden loben, lob, danke sagen, sich bedanken, anerkennung, wertschätzung, ruf, rolle honoured member
Did somebody do something great? Say it so that it lasts: `!honour @user for the great guide`

- **Together:** it counts as soon as enough others click **I agree**
- **The reward:** in the main community, the person gets 1 HONOUR, a token that nobody can buy from me or tip
- **Rare:** the same person can be honoured only once a month
- **Who can take part:** everybody who has been here for a while and writes now and then. To confirm, your account must not be new

`!honour` shows how often you were honoured, `!honour top` the most honoured.
+ tip, rain

## balance: 💰 How do I see my balance?
= how many coins you have at Harvey, and your latest transactions
? check my balance, how much do i have, show my coins, my transactions, transaction history, account overview
? kontostand, guthaben anzeigen, wie viel habe ich, meine coins sehen, verlauf, buchungen anzeigen, zeig mein guthaben
- **Your balance:** `!bal`
- **Your latest 10 transactions:** `!history`
+ safe, help

## safe: 🔒 Are my coins safe here?
= trust, custody, hacks and scams, how much to keep at Harvey
? is this safe, security, hacked, can i trust you, scam, who holds the keys, custody, how much should i keep here
? sicher, sicherheit, kann ich dir vertrauen, betrug, gehackt, wer hat die schlüssel, wie viel soll ich hier lassen
**I hold the keys, not you.** Keep only small amounts here for tipping, and withdraw the rest to your own wallet. See `!terms`.

⚠️ I never ask for your passphrase, and I never send you a deposit address if you didn't ask.
### de: 🔒 Sind meine Coins hier sicher?
**Die Schlüssel habe ich, nicht du.** Lass nur kleine Beträge für Trinkgeld hier und zahle den Rest an deine eigene Wallet aus. Siehe `!terms`.

⚠️ Ich frage nie nach deiner Passphrase, und ich schicke dir nie eine Einzahlungsadresse, wenn du nicht danach gefragt hast.
+ withdraw, wallets

## jokes: 🎭 Jokes and roasts
= getting a Signum joke, choosing a language or topic, automatic joke selection and voluntary personal roasts
? joke, jokes, how do I get a joke, tell me a joke, joke help, supported jokes, roastme, how can I get roasted
? Witz, Witze, erzähl mir einen Witz, wie kann ich mich rösten lassen
Try `!joke` for a random joke in English or `!joke de mining` for a German mining joke. See `!joke help` for topics.

Reply to a message with `!joke auto` to match its topic. For example, “Necesito más discos duros” plus `!joke de auto` gets a German mining joke. No match? You get a random regular joke.

`!joke roast` pokes fun at the community. `!roastme` mentions you, even if you reply to someone else. Everyone in the chat can see it.

Language codes: en, de, es, fr, hi, id, it, ja, ko, nl, pl, pt, ro, ru, tr, uk, vi, yue, zh.
### de: 🎭 Witze und Roasts
Mit `!joke` bekommst du einen zufälligen englischen Witz, mit `!joke de mining` einen deutschen Mining-Witz. Alle Themen findest du unter `!joke help`.

Antworte mit `!joke de auto` auf eine Nachricht. Bei „Necesito más discos duros“ bekommst du einen deutschen Mining-Witz. Ohne Treffer wähle ich einen normalen Witz nach dem Zufallsprinzip.

`!joke roast` nimmt die Community aufs Korn. `!roastme de` erwähnt dich, auch wenn du jemand anderem antwortest. Alle im Chat können den Roast lesen.

Sprachcodes: en, de, es, fr, hi, id, it, ja, ko, nl, pl, pt, ro, ru, tr, uk, vi, yue, zh.

## help: 🆘 Something went wrong, who can help?
= contacting the admin, errors, the bot does not work
? support, contact, who is the admin, i have a problem, need help, error, bug, not working, broken, stuck, bot does not react, whom do i ask
? hilfe, ich brauche hilfe, fehler, kontakt, geht nicht, funktioniert nicht, kaputt, problem, ansprechpartner, an wen wenden, bot reagiert nicht
Please contact {admin}, with the transaction ID if there is one.

⚠️ Never share your passphrase with anyone.
### de: 🆘 Etwas ist schiefgegangen, wer hilft mir?
Wende dich bitte an {admin}, am besten mit der Transaktions-ID, falls es eine gibt.

⚠️ Gib niemals deine Passphrase weiter.
+ waiting, memo
