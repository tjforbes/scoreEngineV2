package ca.islandhealth.cldscoringv2.controller;

import ca.islandhealth.cldscoringv2.service.ScoringServiceV2;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v2")
public class ScoreControllerV2 {

    private final ScoringServiceV2 service;

    public ScoreControllerV2(ScoringServiceV2 service) {
        this.service = service;
    }

    @GetMapping("/ping")
    public String ping() {
        return "pong-v2";
    }

    @PostMapping(path = "/score-genlab", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> score(@RequestBody Map<String, Object> body) {
        try {
            String fileName = body == null ? null : (String) body.get("fileName");
            if (fileName == null || fileName.isBlank()) {
                return ResponseEntity.badRequest().body(Map.of("error", "fileName is required"));
            }
            Integer goal = null;
            Object g = body.get("targetGoalElements");
            if (g instanceof Number) goal = ((Number) g).intValue();

            Map<String, Object> res = service.score(fileName.trim(), goal);
            return ResponseEntity.ok(res);
        }
        catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().body(Map.of(
                    "error",
                    e.getMessage() != null ? e.getMessage() : e.getClass().getName()
            ));
        }
    }
}
