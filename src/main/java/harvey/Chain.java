package harvey;

import java.util.Collections;
import java.util.List;

public interface Chain {

    public String getTicker();
  
    public String getTickerDisplay();
  
	public String getSymbol();

	public String getFeeText();

	public long getMaxTip();
	
	/** @return what the user has to do for a deposit */
	public default Message getDepositMessage(String user) throws Exception {
		throw new Exception(getTickerDisplay() + " is not available");
	}

	/** Only for the disabled chains, all others use {@link #getDepositMessage} */
	public default void showDepositMessage(String user, String[] args) {
		throw new UnsupportedOperationException();
	}

	public long getBalance(String user);
	
	/**
	 * @return a line for each deposit or withdrawal of the user that is still being confirmed
	 */
	public default List<String> getPending(String user) throws Exception {
		return Collections.emptyList();
	}

	public long getWalletBalance();

	/** @return how much was ever issued of a token that belongs to our own wallet, otherwise 0 */
	public default long getIssued() throws Exception {
		return 0;
	}
	
	public long getHeight();

	/**
	 * @return the SIGNA price (if a Signum token) or 0.
	 */
	public long getSignaPrice();
	
	/**
	 * @return the USD price if available or 0.
	 */
	public double getUSDPrice();

	public String format(long amount);

	public long parse(String amount) throws Exception;

	public void withdraw(String user, String userAddress, String amount, int withdrawFee) throws Exception;
	
	public boolean isTestnet();

}