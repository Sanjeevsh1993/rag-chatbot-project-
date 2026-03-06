package com.example.rag.util;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates a sample HR Policy PDF for testing the RAG chatbot.
 *
 * Usage (from project root):
 *   mvn compile exec:java -Dexec.mainClass="com.example.rag.util.SamplePdfGenerator"
 *
 * Produces: hr-policy.pdf
 *
 * Then ingest it:
 *   curl -F "file=@hr-policy.pdf" http://localhost:8080/documents/ingest
 */
public class SamplePdfGenerator {

    private static final float MARGIN = 50;
    private static final float PAGE_HEIGHT = 842;
    private static final float LINE_HEIGHT = 16;
    private static final float HEADING_SIZE = 13;
    private static final float BODY_SIZE = 10;

    public static void main(String[] args) throws IOException {
        String out = args.length > 0 ? args[0] : "hr-policy.pdf";
        generate(out);
        System.out.println("Generated: " + out);
        System.out.println("Now run:   curl -F \"file=@" + out + "\" http://localhost:8080/documents/ingest");
    }

    public static void generate(String outputPath) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            addCoverPage(doc);
            addSection(doc, "1. Annual Leave Policy", ANNUAL_LEAVE);
            addSection(doc, "2. Sick Leave Policy", SICK_LEAVE);
            addSection(doc, "3. Work From Home Policy", WORK_FROM_HOME);
            addSection(doc, "4. Performance Review Policy", PERFORMANCE_REVIEW);
            addSection(doc, "5. Code of Conduct", CODE_OF_CONDUCT);
            addSection(doc, "6. Compensation and Benefits", COMPENSATION);
            addSection(doc, "7. Grievance Policy", GRIEVANCE);
            doc.save(outputPath);
        }
    }

    private static void addCoverPage(PDDocument doc) throws IOException {
        PDPage page = new PDPage();
        doc.addPage(page);
        try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
            writeLine(cs, PDType1Font.HELVETICA_BOLD, 18, MARGIN, PAGE_HEIGHT - 150,
                    "Acme Corp - Human Resources Policy Document");
            writeLine(cs, PDType1Font.HELVETICA, BODY_SIZE, MARGIN, PAGE_HEIGHT - 185,
                    "Version 3.1  |  Effective: January 1, 2025  |  HR Department");
            writeLine(cs, PDType1Font.HELVETICA, BODY_SIZE, MARGIN, PAGE_HEIGHT - 215,
                    "This document outlines official HR policies. All employees must read and comply.");
        }
    }

    private static void addSection(PDDocument doc, String heading, String[] paragraphs)
            throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("H:" + heading);
        for (String para : paragraphs) {
            lines.addAll(wrap(para, 95));
            lines.add("");
        }

        float y = PAGE_HEIGHT - MARGIN;
        PDPage page = new PDPage();
        doc.addPage(page);
        PDPageContentStream cs = new PDPageContentStream(doc, page);

        for (String line : lines) {
            if (y < MARGIN + LINE_HEIGHT) {
                cs.close();
                page = new PDPage();
                doc.addPage(page);
                cs = new PDPageContentStream(doc, page);
                y = PAGE_HEIGHT - MARGIN;
            }
            if (line.startsWith("H:")) {
                writeLine(cs, PDType1Font.HELVETICA_BOLD, HEADING_SIZE,
                        MARGIN, y, line.substring(2));
                y -= LINE_HEIGHT * 1.6f;
            } else if (line.isEmpty()) {
                y -= LINE_HEIGHT * 0.5f;
            } else {
                writeLine(cs, PDType1Font.HELVETICA, BODY_SIZE, MARGIN, y, line);
                y -= LINE_HEIGHT;
            }
        }
        cs.close();
    }

    private static void writeLine(PDPageContentStream cs, PDType1Font font, float size,
                                   float x, float y, String text) throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
    }

    private static List<String> wrap(String text, int max) {
        List<String> lines = new ArrayList<>();
        String[] words = text.split(" ");
        StringBuilder cur = new StringBuilder();
        for (String w : words) {
            if (cur.length() + w.length() + 1 > max) {
                if (cur.length() > 0) { lines.add(cur.toString().trim()); cur.setLength(0); }
            }
            cur.append(w).append(' ');
        }
        if (cur.length() > 0) lines.add(cur.toString().trim());
        return lines;
    }

    // ── HR Policy Content ─────────────────────────────────────────────────────

    private static final String[] ANNUAL_LEAVE = {
        "All full-time employees are entitled to 20 days of paid annual leave per calendar year. Part-time employees receive leave on a pro-rata basis calculated according to their contracted working hours.",
        "Leave must be requested through the HR portal at least 5 working days in advance for periods up to 5 days, and at least 4 weeks in advance for periods exceeding 5 days.",
        "Unused annual leave of up to 5 days may be carried forward to the following calendar year. Leave exceeding this limit will be forfeited unless a specific exception is approved by the HR Director.",
        "Employees in their probationary period (first 3 months) are not eligible to take annual leave. After probation, leave entitlement accrues from the employee start date.",
        "Leave pay is calculated based on the employee base salary. Public holidays are granted in addition to the 20 days entitlement. If a public holiday falls on a weekend, a substitute weekday off is provided."
    };

    private static final String[] SICK_LEAVE = {
        "Employees are entitled to 10 days of paid sick leave per year. Sick leave is non-cumulative and does not carry over to the following year.",
        "For absences of 1 to 2 consecutive days, employees must notify their direct manager before 9:00 AM on the first day of absence.",
        "For absences of 3 or more consecutive days, employees must provide a medical certificate from a registered practitioner, submitted to HR within 2 working days of returning.",
        "Sick leave to care for an immediate family member (spouse, child, or parent) is allowed for up to 3 days per year and must be declared as family care leave in the HR portal.",
        "Employees who exhaust their sick leave may request to use annual leave. In exceptional cases, unpaid medical leave may be granted at the discretion of the HR Director."
    };

    private static final String[] WORK_FROM_HOME = {
        "Acme Corp supports a hybrid work model. Employees may work from home up to 2 days per week, subject to manager approval and business requirements.",
        "Employees must be reachable on standard communication channels (email, Slack, Teams) during core hours of 9:00 AM to 5:00 PM local time.",
        "The company provides a one-time home office allowance of Rs. 5,000 to eligible employees to set up an ergonomic home workspace.",
        "Company data must be accessed only through the approved VPN and corporate devices. Personal devices must not store confidential company data.",
        "Attendance at mandatory in-office days (Tuesdays and Thursdays) is required for all employees unless a specific exemption is granted by the department head.",
        "Employees on probation or on a Performance Improvement Plan are not eligible for work-from-home arrangements until their standing is reinstated."
    };

    private static final String[] PERFORMANCE_REVIEW = {
        "Performance reviews are conducted twice a year: a mid-year check-in in July and an annual review in December. Reviews use a scale from 1 (Below Expectations) to 5 (Exceptional).",
        "Employees complete a self-assessment in the HR portal at least one week before their review, covering goal achievement, competencies, and development areas.",
        "Managers complete the manager assessment and schedule the review conversation. Documentation must be saved in the HR system within 5 business days.",
        "Employees rated 4 or 5 are eligible for the annual merit increase cycle. Employees rated 1 or 2 may be placed on a Performance Improvement Plan (PIP).",
        "A PIP outlines specific goals, timelines, and company support. Failure to meet PIP objectives may result in termination in accordance with company policy.",
        "Promotion nominations are submitted during the annual review. Eligibility requires a minimum of 12 months in the current role and a rating of 4 or higher."
    };

    private static final String[] CODE_OF_CONDUCT = {
        "All employees must demonstrate professionalism, integrity, and respect in every interaction with colleagues, clients, and stakeholders.",
        "Discrimination, harassment, or bullying based on race, gender, religion, nationality, disability, age, or sexual orientation is strictly prohibited and results in disciplinary action.",
        "Employees must disclose any actual or perceived conflicts of interest to HR promptly, including personal relationships with vendors, clients, or competitors.",
        "Company assets including laptops, software licenses, and intellectual property must be used solely for legitimate business purposes.",
        "Confidential company, client, or employee information must not be disclosed to unauthorised persons. This obligation continues after employment ends.",
        "Misconduct should be reported via the confidential Whistleblower Hotline at 1800-HR-CARE or ethics@acmecorp.com. Retaliation against whistleblowers is strictly prohibited."
    };

    private static final String[] COMPENSATION = {
        "Salaries are reviewed annually during the December performance review cycle. Merit increases are based on individual ratings and prevailing market benchmarks.",
        "Employees are paid on the last working day of every month via direct bank transfer. Payslips are available in the employee self-service portal by the 25th of each month.",
        "A performance-linked variable pay component is available for eligible roles. Targets and payout structures are communicated at the start of each financial year.",
        "Medical insurance is provided for employees and immediate family (spouse and up to 2 children). The company covers 100% of employee premiums and 50% of dependent premiums.",
        "Employees participate in the Provident Fund from the date of joining. The company contributes 12% of basic salary. Gratuity is payable after 5 years of continuous service per applicable law."
    };

    private static final String[] GRIEVANCE = {
        "Acme Corp provides a fair and transparent process for employees to raise workplace concerns.",
        "Step 1 - Informal Resolution: The employee discusses the concern directly with their manager or the involved party within 5 working days of the incident.",
        "Step 2 - Formal Complaint: If informal resolution fails, the employee submits a written complaint to HR within 10 working days describing the grievance and prior resolution attempts.",
        "Step 3 - Investigation: HR acknowledges receipt within 2 working days and appoints an independent investigator. The investigation is completed within 15 working days.",
        "Step 4 - Resolution: A written resolution letter is shared with all parties. If the grievance is upheld, corrective action is taken. The employee may appeal within 10 working days.",
        "All grievance proceedings are treated with strict confidentiality. Employees are protected from retaliation and may request HR support throughout the process."
    };
}
