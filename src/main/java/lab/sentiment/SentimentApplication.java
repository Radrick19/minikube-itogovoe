package lab.sentiment;

import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
@RestController
public class SentimentApplication {
    private final SentimentModel model = SentimentModel.load();
    private final String pod = System.getenv().getOrDefault("HOSTNAME", "local");

    public static void main(String[] args) {
        SpringApplication.run(SentimentApplication.class, args);
    }

    @GetMapping("/api/sentiment")
    public Map<String, String> sentiment(@RequestParam String text) {
        if (text.isBlank() || text.length() > 4096) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expected 1–4096 characters");
        }
        return Map.of("sentiment", model.predict(text), "pod", pod);
    }
}
