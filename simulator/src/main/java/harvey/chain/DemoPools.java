package harvey.chain;

import java.util.List;

/** Fixed inputs for the real pricing and staking calculators. No node or price feed. */
public final class DemoPools {
	private DemoPools() {}

	public static SwapInfo swap() {
		return new SwapInfo(List.of("1"), id -> new SwapInfo.Pool(id,
				new SwapInfo.Reserve("SIGNA", 500_000), new SwapInfo.Reserve("TRT", 100_000), 0.003, 1.8));
	}

	public static StakingInfo staking() {
		return new StakingInfo(List.of("2"), id ->
				new StakingInfo.Pool(id, "TRT", 995_000, 1600, 1000, 30.4, 0.9, null, 0));
	}
}
