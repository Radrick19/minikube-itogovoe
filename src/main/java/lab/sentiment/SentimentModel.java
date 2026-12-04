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

    // Each length-2 array stores occurrence counts for positive and negative samples.
    private final Map<String, int[]> words = new HashMap<>();
    private final int[] tokenTotals = new int[2];
    private final int[] documentTotals = new int[2];

    static SentimentModel load() {
        var model = new SentimentModel();
        var input = Objects.requireNonNull(SentimentModel.class.getResourceAsStream("/training.tsv"));
        try (var rows = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            for (String line; (line = rows.readLine()) != null;) {
                var fields = line.split("\t", 2);
                int label = switch (fields[0]) {
                    case "positive" -> 0;
                    case "negative" -> 1;
                    default -> throw new IllegalStateException("Unknown training label");
                };
                model.documentTotals[label]++;
                var tokens = WORD.matcher(fields[1].toLowerCase(Locale.ROOT));
                while (tokens.find()) {
                    model.words.computeIfAbsent(tokens.group(), unused -> new int[2])[label]++;
                    model.tokenTotals[label]++;
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException("Cannot read sentiment training data", error);
        }
        return model;
    }

    String predict(String text) {
        double odds = Math.log((double) documentTotals[0] / documentTotals[1]);
        var tokens = WORD.matcher(text.toLowerCase(Locale.ROOT));
        int knownWords = 0;
        var vocabulary = words.size();
        while (tokens.find()) {
            var counts = words.get(tokens.group());
            if (counts == null) {
                continue;
            }
            knownWords++;
            odds += Math.log((counts[0] + 1.0) / (tokenTotals[0] + vocabulary))
                  - Math.log((counts[1] + 1.0) / (tokenTotals[1] + vocabulary));
        }
        if (knownWords == 0 || Math.abs(odds) < 0.25) {
            return "neutral";
        }
        return odds > 0 ? "positive" : "negative";
    }
}
