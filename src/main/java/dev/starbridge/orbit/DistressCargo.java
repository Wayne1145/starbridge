package dev.starbridge.orbit;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/**
 * Space supplies recovered from a distress beacon, chosen only from items this server actually
 * registers. Galacticraft and Advanced Rocketry are optional; with neither installed this yields
 * nothing and the vanilla loot table is used alone. Pure rules, no game state.
 */
public final class DistressCargo {
    public record Candidate(String item, int min, int max, int weight) {
        public Candidate {
            if (item == null || min < 1 || max < min || weight < 1) throw new IllegalArgumentException("Invalid candidate");
        }
    }

    public record Pick(String item, int count) {}

    /** Ids follow Retrofit's naming: mod id + the original unlocalized name in lower case. */
    public static final List<Candidate> SPACE = List.of(
            new Candidate("galacticraftcore:item.oxygentanklightfull", 1, 2, 20),
            new Candidate("galacticraftcore:item.oxygentankmedfull", 1, 1, 8),
            new Candidate("galacticraftcore:item.oxygenmask", 1, 1, 5),
            new Candidate("galacticraftcore:item.oxygengear", 1, 1, 5),
            new Candidate("advancedrocketry:item.bucketrocketfuel", 1, 2, 14),
            new Candidate("advancedrocketry:item.bucketoxygen", 1, 2, 10),
            new Candidate("advancedrocketry:item.buckethydrogen", 1, 2, 8),
            new Candidate("advancedrocketry:item.carbonscrubbercartridge", 1, 1, 5),
            new Candidate("advancedrocketry:item.thermite", 2, 6, 6));
    public static final int ROLLS = 2;

    private DistressCargo() {}

    /** {@code rolls} weighted picks among the candidates that {@code exists}; empty if none exist. */
    public static List<Pick> pick(List<Candidate> candidates, Predicate<String> exists, RandomGenerator random, int rolls) {
        var available = candidates.stream().filter(c -> exists.test(c.item())).toList();
        if (available.isEmpty() || rolls <= 0) return List.of();
        int total = available.stream().mapToInt(Candidate::weight).sum();
        var picks = new ArrayList<Pick>(rolls);
        for (int roll = 0; roll < rolls; roll++) {
            int ticket = random.nextInt(total);
            for (var candidate : available) {
                ticket -= candidate.weight();
                if (ticket < 0) {
                    picks.add(new Pick(candidate.item(), candidate.min() + random.nextInt(candidate.max() - candidate.min() + 1)));
                    break;
                }
            }
        }
        return List.copyOf(picks);
    }
}
