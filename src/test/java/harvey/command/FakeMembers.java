package harvey.command;

import harvey.service.Members;

/** All accounts are old, except the one of the user "new". */
class FakeMembers implements Members {

	boolean seesAll = true;

	@Override
	public Long getJoined(String community, String user) {
		return null;
	}

	@Override
	public boolean isAccountCreatedBefore(String user, long time) {
		return !user.equals("new");
	}

	@Override
	public boolean isBot(String community, String user) {
		return user.equals("bot");
	}

	@Override
	public boolean seesAllMessages(String community) {
		return seesAll;
	}
}
