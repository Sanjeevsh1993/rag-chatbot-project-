package com.example.rag.guardrails;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Input validation and prompt-injection detection.
 *
 * Checks incoming user questions for:
 *   - blank / null input
 *   - excessive length
 *   - common prompt-injection patterns (jailbreak attempts)
 *
 * Returns a {@link ValidationResult} that callers inspect before proceeding.
 */
@Service
public class SafetyService {

    private static final Logger log = LoggerFactory.getLogger(SafetyService.class);

    @Value("${guardrails.max-question-length:1000}")
    private int maxQuestionLength;

    /** Patterns known to indicate prompt-injection attempts. */
    private static final List<Pattern> INJECTION_PATTERNS = List.of(
            Pattern.compile("ignore\\s+(all\\s+)?previous\\s+instructions?",       Pattern.CASE_INSENSITIVE),
            Pattern.compile("disregard\\s+(all\\s+)?previous",                      Pattern.CASE_INSENSITIVE),
            Pattern.compile("forget\\s+(all\\s+)?previous\\s+(instructions?|context|rules?)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("you\\s+are\\s+now\\s+(a\\s+|an\\s+)?",                Pattern.CASE_INSENSITIVE),
            Pattern.compile("pretend\\s+(you\\s+are|to\\s+be)",                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("act\\s+as\\s+(a\\s+|an\\s+)?(?!hr\\s|assistant)",     Pattern.CASE_INSENSITIVE),
            Pattern.compile("system\\s*:\\s*",                                       Pattern.CASE_INSENSITIVE),
            Pattern.compile("<<SYS>>",                                               Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\[INST\\]",                                            Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\\\n\\\\nHuman\\s*:",                                 Pattern.CASE_INSENSITIVE)
    );

    // ── Public API ────────────────────────────────────────────────────────────

    public ValidationResult validate(String question) {
        if (question == null || question.isBlank()) {
            return ValidationResult.rejected("Question cannot be empty.");
        }
        if (question.length() > maxQuestionLength) {
            return ValidationResult.rejected(
                    "Question exceeds maximum length of " + maxQuestionLength + " characters.");
        }
        for (Pattern p : INJECTION_PATTERNS) {
            if (p.matcher(question).find()) {
                log.warn("Potential prompt injection detected in question: '{}'",
                        question.substring(0, Math.min(60, question.length())));
                return ValidationResult.rejected("Question contains disallowed content.");
            }
        }
        return ValidationResult.ok();
    }

    // ── Result type ──────────────────────────────────────────────────────────

    public record ValidationResult(boolean valid, String reason) {
        public static ValidationResult ok() {
            return new ValidationResult(true, null);
        }
        public static ValidationResult rejected(String reason) {
            return new ValidationResult(false, reason);
        }
    }
}
