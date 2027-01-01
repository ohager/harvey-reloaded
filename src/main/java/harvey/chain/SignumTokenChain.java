package harvey.chain;

import java.util.List;
import java.util.Map;

import signumj.entity.SignumValue;
import harvey.Chain;
import harvey.Message;
import harvey.chain.SignumChain.Token;

/** A token on the Signum blockchain, see SignumTokens for the list. */
public class SignumTokenChain implements Chain {

	private static final Map<String, String> SYMBOLS = Map.of("TRT", "\u0167", "CSLICE", "CSLICES");

	String ticker, symbol;
	long maxTip;
	long factor;
	
	SignumChain signum;
	Token token;
	
	SignumTokenChain(SignumChain signum, SignumTokens.Spec spec) {
		this.ticker = spec.ticker();
		this.symbol = SYMBOLS.getOrDefault(ticker, ticker);
		this.signum = signum;
		// NQT for the smallest part of the token
		this.factor = SignumValue.fromSigna(1).longValue() / (long) Math.pow(10, spec.decimals());
		
		maxTip = signum.getMaxTip()/factor;
		
		token = signum.addToken(spec.id(), ticker, factor);
	}

	@Override
	public String getTicker() {
		return ticker;
	}
	
    @Override
    public String getTickerDisplay() {
        return getTicker();
    }

	@Override
	public String getSymbol() {
		return symbol;
	}

	@Override
	public String getFeeText() {
		return signum.getTransactionFee().toUnformattedString() + " (paid in SIGNA, token ID: " + token.id.getID() + ")";
	}

	@Override
	public long getMaxTip() {
		return maxTip;
	}

	@Override
	public Message getDepositMessage(String user) throws Exception {
		return signum.getDepositMessage(user, ticker, ticker);
	}

	@Override
	public long getBalance(String user) {
		return signum.getBalance(user, ticker);
	}

	@Override
	public List<String> getPending(String user) throws Exception {
		return signum.getPending(user, this);
	}

	@Override
	public long getWalletBalance() {
		return token.balance;
	}

	@Override
	public long getIssued() throws Exception {
		return signum.getIssued(token);
	}

	@Override
	public long getSignaPrice() {
		return token.price;
	}
	@Override
	public double getUSDPrice() {
		return 0;
	}

	@Override
	public String format(long amount) {
		return SignumValue.fromNQT(amount*factor).toUnformattedString();
	}

	@Override
	public long parse(String amount) throws Exception {
		return SignumValue.fromSigna(amount).longValue()/factor;
	}

	@Override
	public void withdraw(String user, String userAddress, String amount, int withdrawFee) throws Exception {
		signum.withdrawToken(this, user, userAddress, amount, withdrawFee);
	}

	@Override
	public boolean isTestnet() {
		return signum.isTestnet();
	}
	
	@Override
	public long getHeight() {
	  return signum.getHeight();
	}
}
