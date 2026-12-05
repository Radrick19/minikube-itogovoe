package lab.sentiment;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

final class SentimentModel {
    private static final Pattern WORD = Pattern.compile("\\p{L}+");

    private static final int POSITIVE = 0;
    private static final int NEGATIVE = 1;
    private static final double NEUTRAL_MARGIN = 0.25;

    private final Map<String, int[]> wordCounts = new HashMap<>();
    private final int[] tokenTotals = new int[2];
    private final int[] documentTotals = new int[2];

    static SentimentModel load() {
        var model = new SentimentModel();
        var input = Objects.requireNonNull(SentimentModel.class.getResourceAsStream("/training.tsv"));
        try (var rows = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            for (String line; (line = rows.readLine()) != null;) {
                var fields = line.split("\t", 2);
                int label = switch (fields[0]) {
                    case "positive" -> POSITIVE;
                    case "negative" -> NEGATIVE;
                    default -> throw new IllegalStateException("Unknown training label");
                };
                model.documentTotals[label]++;
                var tokens = WORD.matcher(fields[1].toLowerCase(Locale.ROOT));
                while (tokens.find()) {
                    model.wordCounts.computeIfAbsent(tokens.group(), unused -> new int[2])[label]++;
                    model.tokenTotals[label]++;
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException("Cannot read sentiment training data", error);
        }
        return model;
    }

    String predict(String text) {
        double odds = Math.log((double) documentTotals[POSITIVE] / documentTotals[NEGATIVE]);
        var tokens = WORD.matcher(text.toLowerCase(Locale.ROOT));
        boolean hasKnownWords = false;
        int vocabularySize = wordCounts.size();
        int positiveDenominator = tokenTotals[POSITIVE] + vocabularySize;
        int negativeDenominator = tokenTotals[NEGATIVE] + vocabularySize;
        while (tokens.find()) {
            var counts = wordCounts.get(tokens.group());
            if (counts == null) {
                continue;
            }
            hasKnownWords = true;
            odds += Math.log((counts[POSITIVE] + 1.0) / positiveDenominator)
                    - Math.log((counts[NEGATIVE] + 1.0) / negativeDenominator);
        }
        if (!hasKnownWords || Math.abs(odds) < NEUTRAL_MARGIN) {
            return "neutral";
        }
        return odds > 0 ? "positive" : "negative";
    }
}
