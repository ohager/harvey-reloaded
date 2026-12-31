package harvey.discord;

import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import harvey.Message;
import harvey.command.ButtonBoard;
import harvey.command.ButtonPost;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.TextChannel;
import net.dv8tion.jda.api.interactions.components.Button;
import net.dv8tion.jda.api.requests.restaction.MessageAction;

/** Shows messages with a button on Discord. */
public class DiscordButtonBoard implements ButtonBoard {

	private static final Logger log = LoggerFactory.getLogger(DiscordButtonBoard.class);

	private final JDA jda;

	public DiscordButtonBoard(JDA jda) {
		this.jda = jda;
	}

	@Override
	public CompletableFuture<String> show(ButtonPost post, Message message) {
		TextChannel channel = jda.getTextChannelById(post.channel());
		if(channel == null)
			throw new IllegalStateException("cannot write in channel " + post.channel());
		return channel.sendMessageEmbeds(DiscordMessenger.toEmbed(message))
				.setActionRow(Button.success(post.buttonData(), post.buttonText()))
				.submit().thenApply(sent -> sent.getId());
	}

	@Override
	public void update(ButtonPost post, Message message) {
		try {
			TextChannel channel = jda.getTextChannelById(post.channel());
			if(channel == null)
				return;
			MessageAction edit = channel.editMessageEmbedsById(post.message(), DiscordMessenger.toEmbed(message));
			(post.isOpen() ? edit : edit.setActionRows()).queue(null,
					error -> log.warn("could not update {}: {}", post.buttonData(), error.toString()));
		}
		catch (RuntimeException e) {
			// for example if we may not write there anymore
			log.warn("could not update {}: {}", post.buttonData(), e.toString());
		}
	}
}
