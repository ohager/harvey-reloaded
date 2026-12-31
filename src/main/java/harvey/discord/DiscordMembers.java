package harvey.discord;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import harvey.service.Members;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.utils.TimeUtil;

/** What Discord knows about its users. A community is a server. */
public class DiscordMembers implements Members {

	private static final Logger log = LoggerFactory.getLogger(DiscordMembers.class);

	private final JDA jda;

	public DiscordMembers(JDA jda) {
		this.jda = jda;
	}

	/** @return null if the user is not there */
	private Member find(String community, String user) {
		try {
			Guild guild = jda.getGuildById(community);
			if(guild == null)
				return null;
			Member member = guild.getMemberById(user);
			return member != null ? member : guild.retrieveMemberById(user).complete();
		}
		catch (RuntimeException e) {
			log.warn("cannot get member {} of server {}: {}", user, community, e.getMessage());
			return null;
		}
	}

	@Override
	public Long getJoined(String community, String user) {
		Member member = find(community, user);
		return member == null || !member.hasTimeJoined() ? null : member.getTimeJoined().toInstant().toEpochMilli();
	}

	@Override
	public boolean isAccountCreatedBefore(String user, long time) {
		return isCreatedBefore(user, time);
	}

	/** The ID contains the time when the account was created */
	static boolean isCreatedBefore(String user, long time) {
		return user.matches("\\d{1,19}") && TimeUtil.getTimeCreated(Long.parseLong(user)).toInstant().toEpochMilli() <= time;
	}

	@Override
	public boolean isBot(String community, String user) {
		Member member = find(community, user);
		return member != null && member.getUser().isBot();
	}

	@Override
	public boolean seesAllMessages(String community) {
		return true;
	}
}
