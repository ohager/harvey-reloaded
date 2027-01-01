package harvey.chain;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.apache.commons.codec.binary.Hex;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import signumj.crypto.SignumCrypto;
import signumj.entity.SignumAddress;
import signumj.entity.SignumID;
import signumj.entity.SignumTimestamp;
import signumj.entity.SignumValue;
import signumj.entity.response.Account;
import signumj.entity.response.Asset;
import signumj.entity.response.AssetBalance;
import signumj.entity.response.AssetOrder;
import signumj.entity.response.Block;
import signumj.entity.response.FeeSuggestion;
import signumj.entity.response.Transaction;
import signumj.entity.response.TransactionAppendix;
import signumj.response.appendix.EncryptedMessageAppendix;
import signumj.response.appendix.PlaintextMessageAppendix;
import signumj.response.attachment.AssetTransferAttachment;
import signumj.service.NodeService;
import signumj.util.SignumUtils;
import harvey.Chain;
import harvey.Database;
import harvey.Database.Booking;
import harvey.Main;
import harvey.Message;
import harvey.Messenger;
import io.reactivex.Single;

public class SignumChain extends TimerTask implements Chain {

    public static final String TICKER_SIGNUM = "SIGNUM";
    public static final String TICKER_SIGNA = "SIGNA";
    /** Name of the coin until 2021, still found in old addresses, configurations, and habits */
    private static final String OLD_TICKER = "BURST";
	public static final String SYMBOL = "\uA7A8";
	public static final SignumValue ONE_SIGNA = SignumValue.fromSigna(1);

	private MessageDigest digest;
	private Logger log = LoggerFactory.getLogger(SignumChain.class);

	private Database db;
	private SignumWithdrawals withdrawals;
	private PendingPayments pendingPayments;
	private UnmatchedDeposits unmatchedDeposits;

	private Messenger messenger;
	/** gets the fees */
	private String botId;

	private NodeService NS;
	private SignumAddress address;
	private int nconfs;
	private SignumValue maxtip;

	private String passphrase;

	private byte[] pubkey;
	private byte[] privkey;

	private boolean testnet;

	private FeeSuggestion suggestedFee;
	private Account wallet;

	private Set<String> pendingTxs = new HashSet<>();
	private HashMap<String, Token> tokens = new HashMap<>();
	private final List<Chain> tokenChains = new ArrayList<>();
  private int blockHeight;
	private long minDeposit;
	private volatile long lastBlockTime;
	/** About a day, so that a deposit is still found after problems */
	private static final int LOOKBACK_BLOCKS = 360;
	private volatile long lastUpdate;

	public static class Token {
		SignumID id;
		String ticker;
		long balance;
		long factor;
		long price;
	}

	public static void main(String[] args) throws Exception {
		FileInputStream input = new FileInputStream(Main.CONFIG_FILE);
		Properties conf = new Properties();
		conf.load(input);

		SignumChain signum = new SignumChain(conf, null, null, null, text -> {});
		signum.run();
		for (Chain token : signum.getTokenChains())
			System.out.println(token.getTicker() + " " + token.getWalletBalance());
	}

	/**
	 * @return the ticker used internally and in the database, for any name users
	 * or old configurations have for the native coin
	 */
	public static String toTicker(String name) {
		String ticker = name.toUpperCase();
		if(ticker.equals(TICKER_SIGNA) || ticker.equals(OLD_TICKER))
			return TICKER_SIGNUM;
		return ticker;
	}

	/** Reads SIGNUM.name, or BURST.name from a configuration made before the renaming. */
	public static String getSetting(Properties conf, String name, String defaultValue) {
		return conf.getProperty(TICKER_SIGNUM + "." + name,
				conf.getProperty(OLD_TICKER + "." + name, defaultValue));
	}

	/** @param operator is told about deposits that could not be assigned to a user */
	public SignumChain(Properties conf, Database db, Messenger messenger, String botId,
			Consumer<String> operator) throws Exception {
		this.db = db;
		this.messenger = messenger;
		this.botId = botId;

		passphrase = getSetting(conf, "passphrase", null);
		String node = getSetting(conf, "node", null);
		nconfs = Integer.parseInt(getSetting(conf, "nconfs", "1"));
		pendingPayments = new PendingPayments(db, nconfs);
		testnet = getSetting(conf, "testnet", "true").equals("true");
		maxtip = SignumValue.fromSigna(getSetting(conf, "maxtip", "10000"));
		minDeposit = SignumValue.fromSigna(getSetting(conf, "mindeposit", "5")).longValue();

	    // Address prefix and coin name
        SignumUtils.setAddressPrefix(isTestnet() ? "TS" : "S");
        SignumUtils.addAddressPrefix(OLD_TICKER);
        SignumUtils.setValueSuffix("SIGNA");

		address = SignumCrypto.getInstance().getAddressFromPassphrase(passphrase);
		pubkey = SignumCrypto.getInstance().getPublicKey(passphrase);
		privkey = SignumCrypto.getInstance().getPrivateKey(passphrase);

		boolean hasNode = node != null && node.length() > 0;
		if(hasNode)
			NS = NodeService.getUseBestInstance(true, "harvey-bot", node.split(";"));

		// before we listen, otherwise deposits of these tokens would be ignored
		List<SignumTokens.Spec> specs = SignumTokens.parse(getSetting(conf, "tokens", null), isTestnet(), this::getDecimals);
		if(db != null)
			SignumTokens.check(db, specs, isTestnet(), operator);
		for (SignumTokens.Spec spec : specs)
			tokenChains.add(new SignumTokenChain(this, spec));

		if(!hasNode) {
			log.warn("no node set or no db available, not listening");
		}
		else {
			if(db != null) {
				withdrawals = new SignumWithdrawals(db, getTicker(), SignumWithdrawals.connect(node.split(";")),
						withRefunds(messenger, operator));
				unmatchedDeposits = new UnmatchedDeposits(db, withdrawals, new RefundPayer(),
						parseAccounts(getSetting(conf, "topup", "")), operator, SignumTimestamp.now().getTimestamp());
			}

			Timer timer = new Timer("Signum timer");
			timer.scheduleAtFixedRate(this, 0, 30_000);

			log.info("listening for {}", address.getFullAddress());
		}
	}

	private int getDecimals(String tokenId) throws Exception {
		if(NS == null)
			throw new Exception("SIGNUM.node is needed to read the decimals of token " + tokenId);
		try {
			return NS.getAsset(SignumID.fromLong(tokenId)).blockingGet().getDecimals();
		}
		catch (RuntimeException e) {
			throw new Exception("could not read token " + tokenId + " from SIGNUM.tokens, is the ID right and the node online?", e);
		}
	}

	/** @return 0 if the token belongs to somebody else */
	long getIssued(Token token) throws Exception {
		if(NS == null)
			return 0;
		Asset asset = NS.getAsset(token.id).blockingGet();
		return asset.getAccountId().getSignedLongId() == address.getSignedLongId() ? asset.getQuantity().longValue() : 0;
	}

	/** @return the tokens from the configuration */
	public List<Chain> getTokenChains() {
		return Collections.unmodifiableList(tokenChains);
	}

    @Override
    public String getTicker() {
        return TICKER_SIGNUM;
    }

    @Override
    public String getTickerDisplay() {
        return TICKER_SIGNA;
    }

	@Override
	public String getSymbol() {
		return SYMBOL;
	}

	@Override
	public boolean isTestnet() {
		return testnet;
	}

	@Override
	public Message getDepositMessage(String user) throws Exception {
		return getDepositMessage(user, getTicker(), TICKER_SIGNA);
	}

	SignumAddress getAddress() {
		return address;
	}

	synchronized Message getDepositMessage(String user, String ticker, String displayTicker) throws Exception {
		String depositAddress = db.getAddress(user, ticker);
		int addressSeed = 0;
		while(depositAddress == null) {
			if(digest == null)
				digest = MessageDigest.getInstance("SHA-256");

			// create a new one
			byte[] hash = digest.digest((user+ticker+addressSeed).getBytes(StandardCharsets.UTF_8));
			depositAddress = Hex.encodeHexString(hash).substring(32);

			if(db.getUser(depositAddress, getTicker())!=null) {
				// only if this is not already associated to another user,
				// probably not needed but better safe than sorry
				depositAddress = null;
				addressSeed++;
				continue;
			}
			db.setAddress(user, ticker, depositAddress);
		}
		log.info("show deposit, user: {}, ticker: {}, displayTicker: {}, address: {}", user, ticker, displayTicker, address);

		String title = "📥 Deposit instructions";
		String msg = "Please deposit " + (testnet ? "TESTNET" : "") + " **" + displayTicker + "** to\n`" + address.getFullAddress() + "`"
				+ "\n\nWith this **memo message** (plain text or encrypted)\n`" + depositAddress + "`";
		String footer = "If you forget the message your deposit will not be routed to your account, "
				+ "your deposit will be available after " + nconfs + " confirmations.";
		if(ticker.equals(TICKER_SIGNUM)) {
			String fee = SignumValue.fromNQT(UnmatchedDeposits.FEE).toUnformattedString() + " SIGNA";
			msg += "\n\nThe **minimum is " + format(minDeposit) + " " + displayTicker + "**.";
			footer = "Smaller deposits, or without the correct message, are sent back minus " + fee
					+ ". Your deposit will be available after " + nconfs + " confirmations.";
		}
		return Message.of(title, msg).withFooter(footer);
	}

	/** Tells the operator about refunds, which have no user */
	private static Messenger withRefunds(Messenger users, Consumer<String> operator) {
		return (user, message) -> {
			if(!UnmatchedDeposits.isRefund(user))
				return users.send(user, message);
			operator.accept("The refund of " + user + " did not reach the blockchain and is not repeated."
					+ " The coins are still in the wallet, please send them back by hand.");
			return CompletableFuture.completedFuture(true);
		};
	}

	/** @param addresses separated by ; */
	static Set<Long> parseAccounts(String addresses) {
		Set<Long> accounts = new HashSet<>();
		for (String account : addresses.split(";")) {
			if(account.trim().isEmpty())
				continue;
			try {
				accounts.add(SignumAddress.fromRs(account.trim()).getSignedLongId());
			}
			catch (Exception e) {
				throw new IllegalArgumentException("SIGNUM.topup contains an invalid address: " + account);
			}
		}
		return accounts;
	}

	private class RefundPayer implements UnmatchedDeposits.Payer {
		@Override
		public byte[] sign(long recipient, long amount, String message) throws Exception {
			return signRefund(recipient, amount, message);
		}

		@Override
		public void sendMessage(long recipient, String message) throws Exception {
			NS.broadcastTransaction(SignumChain.this.sign(NS.generateTransactionWithMessage(SignumAddress.fromId(recipient),
					pubkey, getMessageFee(), SignumWithdrawals.DEADLINE_MINUTES, message, null))).blockingGet();
		}
	}

	private byte[] signRefund(long recipient, long amount, String message) throws Exception {
		return sign(NS.generateTransactionWithMessage(SignumAddress.fromId(recipient), pubkey, SignumValue.fromNQT(amount),
				getMessageFee(), SignumWithdrawals.DEADLINE_MINUTES, message, null));
	}

	/** @return the fee for a transaction with a message, which needs a second fee unit */
	private SignumValue getMessageFee() throws Exception {
		SignumValue fee = suggestedFee.getCheapFee().multiply(2);
		// the sender's fee has to cover the announcement and the refund
		if(fee.longValue() * 2 > UnmatchedDeposits.FEE)
			throw new Exception("the network fee is too high for refunds at the moment");
		return fee;
	}

	/** @return the message of a payment, null if there is none or it cannot be read */
	private String getMemo(Transaction tx) {
		if(tx.getAppendages() == null)
			return null;
		for (TransactionAppendix append : tx.getAppendages()) {
			if(append instanceof PlaintextMessageAppendix)
				return ((PlaintextMessageAppendix) append).getMessage();
			if(append instanceof EncryptedMessageAppendix) {
				try {
					return new String(((EncryptedMessageAppendix) append).getEncryptedMessage()
							.decrypt(privkey, tx.getSenderPublicKey()), StandardCharsets.UTF_8);
				}
				catch (Exception e) {
					log.debug("cannot decrypt the message of {}: {}", tx.getId().getID(), e.getMessage());
				}
			}
		}
		return null;
	}

	private void handleUnmatched(Transaction tx, String ticker, long amount, long minimum, String memo) {
		if(unmatchedDeposits == null || tx.getSender().getSignedLongId() == address.getSignedLongId())
			return;
		UnmatchedDeposits.Deposit deposit = new UnmatchedDeposits.Deposit();
		deposit.txid = tx.getId().getID();
		deposit.ticker = ticker;
		deposit.sender = tx.getSender().getSignedLongId();
		deposit.amount = amount;
		deposit.minimum = minimum;
		deposit.memo = memo;
		deposit.isPlainPayment = tx.getType() == 0 && tx.getSubtype() == 0;
		deposit.confirmations = tx.getConfirmations();
		deposit.timestamp = tx.getTimestamp().getTimestamp();
		try {
			unmatchedDeposits.handle(deposit);
		}
		catch (Exception e) {
			// tried again with the next update
			log.warn("could not handle deposit {}: {}", deposit.txid, e.toString());
		}
	}

	@Override
	public List<String> getPending(String user) throws Exception {
		return getPending(user, this);
	}

	List<String> getPending(String user, Chain chain) throws Exception {
		return pendingPayments.describe(user, chain.getTicker(), chain::format);
	}

	@Override
	public String getFeeText() {
		return suggestedFee.getCheapFee().toUnformattedString() + " (budget fee)";
	}

	public SignumValue getTransactionFee() {
		return suggestedFee.getCheapFee();
	}

	@Override
	public String format(long value) {
		return SignumValue.fromNQT(value).toUnformattedString();
	}

	@Override
	public long parse(String value) {
		return SignumValue.fromSigna(value).longValue();
	}

	@Override
	public long getBalance(String user) {
		return getBalance(user, TICKER_SIGNUM);
	}

	public long getBalance(String user, String ticker) {
		try {
			return db.getBalance(user, ticker);
		}
		catch (Exception e) {
			e.printStackTrace();
			log.error(e.getMessage());
		}
		return 0L;
	}

	@Override
	public long getMaxTip() {
		return maxtip.longValue();
	}

	@Override
	public void withdraw(String user, String userAddress, String amount, int withdrawFee) throws Exception {
		long balance = db.getBalance(user, TICKER_SIGNUM);

		SignumAddress recipient;

		try {
			recipient = SignumAddress.fromRs(userAddress);
		}
		catch (Exception e) {
			throw new Exception("invalid address:\n`" + userAddress + "`");
		}
		if(NS==null || withdrawals==null) {
			throw new Exception(getTicker() + " under maintenance, try again later");
		}

		if(suggestedFee == null || wallet == null) {
			throw new Exception(getTicker() + " is still starting up, try again in a minute");
		}
		if(recipient.getSignedLongId() == address.getSignedLongId()) {
			throw new Exception("this is my own address, please withdraw to your own wallet");
		}

		SignumValue networkFee = suggestedFee.getCheapFee();
		SignumValue withdrawAmount;
		if(amount!=null) {
			withdrawAmount = SignumValue.fromSigna(amount);
			if(withdrawAmount.longValue() <= 0)
				throw new Exception("invalid amount `" + amount + "`");
		}
		else {
			withdrawAmount = SignumValue.fromNQT(balance);
		}

		SignumValue amountToSend = SignumValue.fromNQT(withdrawAmount.longValue()
				- networkFee.longValue()
				- (withdrawAmount.longValue()*withdrawFee)/1000);
		if(amountToSend.longValue() <= 0)
			throw new Exception("not enough balance to pay the transaction fee");

		if(withdrawAmount.longValue() > balance)
			throw new Exception("not enough balance");

		if(withdrawAmount.longValue() > wallet.getBalance().longValue()) {
			String msg = "not enough SIGNA balance on my hot wallet, try again later";
			log.warn(msg);
			throw new Exception(msg);
		}

		// fees go to BOT user
		long fees = withdrawAmount.longValue() - networkFee.longValue() - amountToSend.longValue();

		byte[] signedTx = sign(NS.generateTransaction(recipient, pubkey, amountToSend, networkFee,
				SignumWithdrawals.DEADLINE_MINUTES, null));
		withdrawals.start(user, signedTx, Arrays.asList(
				new Booking(user, TICKER_SIGNUM, -withdrawAmount.longValue()),
				new Booking(botId, TICKER_SIGNUM, fees)));

		log.info("{} withdraw {} to {}", user, withdrawAmount.longValue(), userAddress);
	}

	public void withdrawToken(SignumTokenChain tokenChain, String user, String userAddress, String amount, int withdrawFee) throws Exception {
		String ticker = tokenChain.getTicker();

		long balance = db.getBalance(user, ticker);
		long signaBalance = db.getBalance(user, TICKER_SIGNUM);

		SignumAddress recipient;

		try {
			recipient = SignumAddress.fromRs(userAddress);
		}
		catch (Exception e) {
			throw new Exception("invalid address:\n`" + userAddress + "`");
		}
		if(NS==null || withdrawals==null) {
			throw new Exception(ticker + " under maintenance, try again later");
		}

		if(suggestedFee == null || wallet == null) {
			throw new Exception(ticker + " is still starting up, try again in a minute");
		}
		if(recipient.getSignedLongId() == address.getSignedLongId()) {
			throw new Exception("this is my own address, please withdraw to your own wallet");
		}

		SignumValue networkFee = suggestedFee.getCheapFee();
		long withdrawAmount;
		if(amount!=null) {
			withdrawAmount = tokenChain.parse(amount);
			if(withdrawAmount <= 0)
				throw new Exception("invalid amount `" + amount + "`");
		}
		else {
			withdrawAmount = balance;
		}

		SignumValue amountToSend = SignumValue.fromNQT(withdrawAmount
				- (withdrawAmount*withdrawFee)/1000);
		if(networkFee.longValue() > signaBalance)
			throw new Exception("not enough SIGNA balance to pay the transaction fee");

		if(withdrawAmount > balance)
			throw new Exception("not enough balance");

		if(withdrawAmount > tokenChain.getWalletBalance()) {
			String msg = "not enough " + ticker + " balance on my hot wallet, try again later";
			log.warn(msg);
			throw new Exception(msg);
		}

		// fees go to BOT user
		long fees = withdrawAmount - amountToSend.longValue();

		byte[] signedTx = sign(NS.generateTransferAssetTransaction(pubkey, recipient,
				tokens.get(ticker).id, amountToSend, null, networkFee, SignumWithdrawals.DEADLINE_MINUTES));
		withdrawals.start(user, signedTx, Arrays.asList(
				new Booking(user, TICKER_SIGNUM, -networkFee.longValue()),
				new Booking(user, ticker, -withdrawAmount),
				new Booking(botId, ticker, fees)));

		log.info("{} withdraw {} to {}", user, withdrawAmount, userAddress);
	}

	private byte[] sign(Single<byte[]> utx) {
		return SignumCrypto.getInstance().signTransaction(privkey, utx.blockingGet());
	}

	@Override
	public void run() {

		try{
			log.debug("checking blockchain");

			if(withdrawals != null)
				withdrawals.process();

			suggestedFee = NS.suggestFee().blockingGet();
			wallet = NS.getAccount(address).blockingGet();
			Block latestBlock = NS.getBlocks(0, 1).blockingGet()[0];
			blockHeight = latestBlock.getHeight();
			lastBlockTime = latestBlock.getTimestamp().getAsInstant().toEpochMilli();

			// Update the supported token balances
			for(Token token : tokens.values()) {
				log.debug("Checking balances for token id {}", token.id.getID());

				for(AssetBalance b : wallet.getAssetBalances()) {
					if(b.getAssetId().getSignedLongId() == token.id.getSignedLongId()) {
						token.balance = b.getBalance().longValue();
						log.debug("Token {} balance is {}", token.ticker, token.balance);
					}
				}

				token.price = 0;
				AssetOrder[] bids = NS.getBidOrders(token.id).blockingGet();
				AssetOrder[] asks = NS.getAskOrders(token.id).blockingGet();
				if(bids.length > 0 && asks.length > 0) {
					token.price = (bids[0].getPrice().longValue() + asks[0].getPrice().longValue()) / 2;
				}
			}

			ArrayList<Transaction> txs = new ArrayList<>();

			Transaction utx[] = NS.getUnconfirmedTransactions(address).blockingGet();
			for (int i = 0; i < utx.length; i++) {
				txs.add(utx[i]);
			}
			Transaction ctxs[] = NS.getAccountTransactions(address, 0, 100, false).blockingGet();
			for (int i = 0; i < ctxs.length; i++) {
				txs.add(ctxs[i]);
			}

			int lastBlockRecorded = 0;
			List<PendingPayments.Deposit> pendingDeposits = new ArrayList<>();

			for (Transaction tx : txs) {

				if(tx.getBlockHeight() < lastBlockRecorded)
					break;

				// Needed because some transactions can be at random order inside the same block
				boolean txRecorded = db.isTransactionRecorded(TICKER_SIGNUM, tx.getId().getID());
				for(Token t : tokens.values()) {
					if(!txRecorded)
						txRecorded = db.isTransactionRecorded(t.ticker, tx.getId().getID());
				}
				if(txRecorded) {
					// keep monitoring the more recent blocks only
					lastBlockRecorded = tx.getBlockHeight() - Math.max(nconfs, LOOKBACK_BLOCKS);
					continue;
				}

				boolean confirmed = tx.getConfirmations() >= nconfs;

				Token token = null;

				if(tx.getRecipient() != null && tx.getRecipient().getSignedLongId()==address.getSignedLongId()) {

					long amount = tx.getAmount().longValue();

					if(tx.getType()==2 && tx.getSubtype()==1) {
						// received a token
						AssetTransferAttachment tokenTransfer = (AssetTransferAttachment) tx.getAttachment();
						amount = SignumValue.fromNQT(tokenTransfer.getQuantityQNT()).longValue();
						for(Token t : tokens.values()) {
							if(t.id.getID().equals(tokenTransfer.getAsset())) {
								token = t;
								break;
							}
						}
						if(token == null) {
							log.info("Received an unsupported token {}", tokenTransfer.getAsset());
							// record it so we don't go for it again later
							db.recordTransaction(botId, TICKER_SIGNUM, tx.getId().getID(), 0);
							continue;
						}
					}

					// zero amount messages are ignored
					if(amount <= 0) {
						log.debug("Ignoring zero amount tx {}", tx.getId().getID());
						continue;
					}

					String txid = tx.getId().getID();
					String userAddress = getMemo(tx);
					String ticker = token == null ? getTicker() : token.ticker;
					String tickerDisplay = token == null ? getTickerDisplay() : token.ticker;
					String user = userAddress == null ? null : db.getUser(userAddress, ticker);
					// tokens have no minimum
					long minimum = token == null ? minDeposit : 0;
					if(user == null || (unmatchedDeposits != null
							&& unmatchedDeposits.isTooSmall(amount, minimum, tx.getTimestamp().getTimestamp())))
						handleUnmatched(tx, ticker, amount, minimum, userAddress);
					else {
						if(confirmed && !db.isTransactionRecorded(ticker, txid)) {
							log.info("transaction {} confirmed for address {}", txid, userAddress);

							db.book(txid, new Booking(user, ticker, amount));
							pendingTxs.remove(txid);
							pendingPayments.removeDeposit(txid);
						}

						if(!confirmed)
							pendingDeposits.add(new PendingPayments.Deposit(txid, user, ticker, amount, tx.getConfirmations()));

						if(confirmed || !pendingTxs.contains(txid)) {
							// report we got the deposit
							String title = confirmed ? "✅ Deposit confirmed" : "⏳ Deposit detected";
							String desc = "Your deposit of **" + SignumValue.fromNQT(amount * (token==null ? 1 : token.factor)).toUnformattedString()
									+ " " + tickerDisplay + "** " + (confirmed ? "was confirmed." :
											"was detected, it will be available after " + nconfs + " confirmations.");
							String footer = "Txid: " + txid + ". Check your balance with the !bal command.";

							messenger.send(user, Message.of(title, desc).withFooter(footer));
						}
						if(!confirmed && !pendingTxs.contains(txid)) {
							log.info("transaction {} identified for address {}", txid, userAddress);
							pendingTxs.add(txid);
						}
					}
				}
			}
			pendingPayments.setDeposits(pendingDeposits);
			lastUpdate = System.currentTimeMillis();
		}
		catch (Exception e) {
			if(isConnectionProblem(e)) {
				log.warn("the node did not answer, trying again in 30 seconds: {}", e.getMessage());
				return;
			}
			log.error(e.getMessage());
			e.printStackTrace();
			return;
		}
	}

	@Override
	public long getWalletBalance() {
		return wallet.getBalance().longValue();
	}

	@Override
	public long getSignaPrice() {
		return 0;
	}

	@Override
	public double getUSDPrice() {
		return 0;
	}

	@Override
	public long getHeight() {
	  return blockHeight;
	}

	/** @return true if the node did not answer, so that trying again may help */
	static boolean isConnectionProblem(Throwable error) {
		for (Throwable cause = error; cause != null; cause = cause.getCause()) {
			if(cause instanceof IOException)
				return true;
		}
		return false;
	}

	/** @return when balances and deposits were last updated completely, 0 if never */
	public long getLastUpdate() {
		return lastUpdate;
	}

	/** @return when the latest block was made, 0 if not known yet */
	public long getLastBlockTime() {
		return lastBlockTime;
	}

	/** @return number of withdrawals that should be final by now, but are not */
	public int countDelayedWithdrawals() throws Exception {
		return withdrawals == null ? 0 : withdrawals.countDelayed(SignumTimestamp.now().getTimestamp());
	}

	public Token addToken(String id, String ticker, long factor) {
		Token token = new Token();
		token.id = SignumID.fromLong(id);
		token.ticker = ticker;
		token.factor = factor;
		tokens.put(token.ticker, token);

		return token;
	}
}
