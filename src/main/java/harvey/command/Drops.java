package harvey.command;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import harvey.Chain;
import harvey.Drop;
import harvey.Message;
import harvey.service.TippingService;
import harvey.service.TippingService.Result;
import harvey.service.TippingService.Status;
import harvey.service.WalletService;

/** Connects the rules for drops with the messages that show them. */
public class Drops {

	/** Data of the button, the ID of the drop follows */
	public static final String BUTTON = "drop:";
	public static final String BUTTON_TEXT = "Get some!";

	private static final Logger log = LoggerFactory.getLogger(Drops.class);

	private final TippingService tipping;
	private final WalletService wallet;
	private final LongSupplier clock;
	private final Map<String, DropBoard> boards = new LinkedHashMap<>();

	/** @param clock time in milliseconds */
	public Drops(TippingService tipping, WalletService wallet, LongSupplier clock) {
		this.tipping = tipping;
		this.wallet = wallet;
		this.clock = clock;
	}

	public static ButtonPost toPost(Drop drop) {
		return new ButtonPost(drop.id(), drop.channel(), drop.message(), drop.receivers().size(), drop.isOpen(), BUTTON_TEXT,
				BUTTON + drop.id());
	}

	/** @param idPrefix drops whose ID starts with it are shown there, the longest one wins */
	public synchronized void addBoard(String idPrefix, DropBoard board) {
		boards.put(idPrefix, board);
	}

	private synchronized DropBoard findBoard(String id) {
		String best = null;
		for (String prefix : boards.keySet()) {
			if(id.startsWith(prefix) && (best == null || prefix.length() > best.length()))
				best = prefix;
		}
		return boards.get(best);
	}

	public Result start(String id, String operationId, String channel, String sender, Chain chain, long total, int shares)
			throws Exception {
		Result result = tipping.startDrop(id, operationId, channel, sender, chain, total, shares, clock.getAsLong());
		if(result.status() != Status.BOOKED)
			return result;
		try {
			Drop drop = tipping.getDrop(id);
			findBoard(id).show(drop, describe(drop)).whenComplete((message, error) -> {
				if(error != null)
					cancel(id, error);
				else
					setMessage(id, message);
			});
		}
		catch (RuntimeException e) {
			// for example if we may not write in this channel
			cancel(id, e);
		}
		return result;
	}

	private void setMessage(String id, String message) {
		try {
			tipping.setDropMessage(id, message);
		}
		catch (Exception e) {
			log.error("could not store the message of drop {}", id, e);
		}
	}

	private void cancel(String id, Throwable reason) {
		log.warn("drop {} could not be shown: {}", id, reason.toString());
		try {
			tipping.closeDrop(id);
		}
		catch (Exception e) {
			// closed later when it expires
			log.error("could not return drop {}", id, e);
		}
	}

	/**
	 * Gives the user a share. Never throws.
	 *
	 * @param messageId the message with the button
	 * @return the answer for this user only
	 */
	public String click(String dropId, String user, String messageId) {
		try {
			Drop.Claim claim = tipping.claimDrop(dropId, user, clock.getAsLong());
			Drop drop = tipping.getDrop(dropId);
			if(drop != null && drop.message() == null) {
				// clicked before we knew the message
				tipping.setDropMessage(dropId, messageId);
				drop = tipping.getDrop(dropId);
			}
			if(drop != null && claim != Drop.Claim.OWN_DROP && claim != Drop.Claim.ALREADY_RECEIVED)
				update(drop);
			return switch (claim) {
				case RECEIVED -> "You got **" + wallet.formatAmount(drop.ticker(), drop.amountEach())
						+ "**! Check it with !bal, or tip someone.";
				case ALREADY_RECEIVED -> "You already got your share of this drop.";
				case OWN_DROP -> "This is your own drop, leave it for the others.";
				case OVER -> "Too late, this drop is over.";
			};
		}
		catch (Exception e) {
			log.error("could not handle a click for drop {}", dropId, e);
			return "Something went wrong, please try again.";
		}
	}

	/** Gives the rest of old drops back, also of those that expired while the bot was down. Never throws. */
	public void closeExpired() {
		try {
			for (Drop drop : tipping.closeExpiredDrops(clock.getAsLong()))
				update(drop);
		}
		catch (Exception e) {
			log.error("could not close expired drops, trying again in a minute", e);
		}
	}

	private void update(Drop drop) {
		DropBoard board = findBoard(drop.id());
		if(board == null || drop.message() == null)
			return;
		try {
			board.update(drop, describe(drop));
		}
		catch (RuntimeException e) {
			log.warn("could not update drop {}: {}", drop.id(), e.toString());
		}
	}

	private Message describe(Drop drop) {
		return Message.of("🎁 Drop!", drop.describe(wallet::formatAmount)).withFooter("Check your !balance or call for !help.");
	}
}
