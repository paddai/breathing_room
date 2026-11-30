package com.breathingroom.backend.dto;

import com.breathingroom.backend.logic.GoalMath;
import com.breathingroom.backend.model.Expense;
import java.util.List;
import java.util.Map;

/** Plain data shapes sent to / received from the React app. Records keep them short and immutable. */
public final class Dtos {

    private Dtos() {}

    // ---- Paycheck ----
    public record DeductionDto(String name, double amount) {}

    public record PaycheckDto(String payType, double hourlyRate, double regularHours, double overtimeHours,
                              double overtimeMultiplier, double salaryAmount, String frequency,
                              double contribution401kPercent, double employerMatchRate, double employerMatchLimit,
                              List<DeductionDto> deductions) {}

    // ---- Summary (dashboard, budget, surplus) ----
    public record SummaryDto(boolean hasPaycheck, double grossPerPeriod, double takeHomePerPeriod, int periodsPerYear,
                             double monthlyTakeHome, double monthlyExpenses, double monthlyDebtMinimums,
                             double monthlySurplus, double totalDebt, Map<String, Double> spendingByCategory,
                             List<Expense> recentExpenses, int goalCount, double goalsSaved, double goalsTarget) {}

    // ---- 401(k) vs debt recommendation ----
    public record RecommendationOption(String id, String label, String detail) {}

    public record RecommendationFacts(boolean hasData, String message, double contributionPercent,
                                      double matchLimitPercent, double contributionAbovePercent,
                                      double amountAbovePerPeriod, String debtName, double debtApr,
                                      double debtBalance, double estimatedAnnualInterestSaved, boolean flagged,
                                      List<RecommendationOption> options) {}

    public record RecommendationDto(RecommendationFacts facts, String explanation, boolean aiUsed, String aiNote) {}

    // ---- Goals ----
    public record GoalInput(String name, double targetAmount, double savedAmount, String targetDate,
                            double monthlyContribution) {}

    public record GoalView(Long id, String name, double targetAmount, double savedAmount, String targetDate,
                           double monthlyContribution, double percentComplete, int monthsLeft,
                           double requiredMonthly, String status) {}

    public record GoalAdvice(GoalView goal, double monthlySurplus, double availableForGoal,
                             List<GoalMath.Option> options, String recommendedOptionId, String explanation,
                             boolean aiUsed, String aiNote) {}

    public record DecisionRequest(String optionId, String status) {}

    public record AddSavingsRequest(double amount) {}

    // ---- Payoff, scenario and paycheck preview (all calculated in Java) ----
    public record DebtInput(String name, double balance, double apr, double minPayment) {}

    public record PayoffRequest(Double extra, List<DebtInput> debts) {}

    public record PayoffStep(String name, int month) {}

    public record PayoffResult(String strategy, int months, boolean paidOff, double totalInterest, List<PayoffStep> order) {}

    public record PayoffComparison(double extra, int debtCount, double totalDebt, PayoffResult avalanche, PayoffResult snowball,
                                   PayoffResult minimumsOnly, String message) {}

    public record ScenarioDto(boolean applicable, String note, double freedGrossPerMonth, double extraToDebtPerMonth, double afterTaxPercent,
                              String targetDebt, double targetApr, PayoffResult current, PayoffResult alternative, int monthsSaved,
                              double interestSaved, double retirementGivenUp, String caution) {}

    public record PaycheckPreview(double grossPerPeriod, int periodsPerYear, double grossPerYear, double totalDeductions,
                                  double k401PerPeriod, double employerMatchPerPeriod, double takeHomePerPeriod, double takeHomePerMonth) {}

    // ---- Accounts ----
    public record AuthRequest(String email, String password) {}

    public record PasswordRequest(String password) {}

    /** role is CUSTOMER or ADMIN. The browser uses it only to choose which screens to show; the server checks it again on every request. */
    public record UserDto(Long id, String email, String role, boolean twoFactorEnabled) {}

    /**
     * Either a finished sign-in (token is set) or a half-finished one:
     * twoFactorRequired = enter the code from your authenticator app; enrollmentRequired = set up 2FA first (administrators).
     * challengeToken is a short-lived proof that the password was right; it cannot open the app by itself.
     */
    public record AuthResponse(String token, long expiresInSeconds, UserDto user, boolean twoFactorRequired,
                               boolean enrollmentRequired, String challengeToken) {}

    // ---- Profile ----
    public record ProfileDto(Long id, String email, String displayName, boolean hasAvatar) {}

    public record ProfileUpdate(String displayName) {}

    public record AvatarUpload(String contentType, String data) {}

    // ---- Health check (compares your numbers with published benchmarks) ----
    public record SourceRef(String id, String label, String url, String asOf) {}

    public record InsightDto(String id, String severity, String title, String detail, List<SourceRef> sources) {}

    public record InsightsDto(String dataNote, int attentionCount, List<InsightDto> insights) {}

    public record BenchmarkDto(String id, String label, double value, String unit, String kind, String asOf, String source, String url, String note) {}

    public record InsightExplanation(String explanation, boolean aiUsed, String note) {}

    // ---- Advisor ----
    public record AskRequest(String question) {}

    public record AdviceOption(String label, String detail, String tradeoff) {}

    /** intent: DEBT, RETIREMENT, SAVINGS, SPENDING or GENERAL. options: 0-3 Java-calculated choices with trade-offs. */
    public record AskResponse(String answer, boolean aiUsed, String note, String intent, List<AdviceOption> options) {}

    public record AiStatus(boolean configured, String model, String provider) {}

    /** Result of a live test call: ok is true only if the provider really answered. */
    public record AiTestResult(boolean ok, String message) {}
}
