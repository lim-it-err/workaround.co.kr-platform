package com.workaround.platform.gateway;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.workaround.platform.gateway.Text.normalizeText;

/**
 * docs/tickets/board.md 와 티켓 md 의 파싱·재작성. repoRoot 가 null 이면(저장소를 못 찾은 경우) 조회만 비어 있다.
 * 쓸 때는 UTF-8 BOM 을 붙인다(PowerShell 시절 유산 — 제거 권고, 동작은 유지).
 */
final class BoardMarkdownRepository {
  static final List<String> STATUSES = List.of("backlog", "started", "need_review", "finished");
  static final String TICKET_METADATA_HEADER = "\uBA54\uD0C0\uB370\uC774\uD130";
  static final String TICKET_FIELD_PRIORITY = "\uC6B0\uC120\uC21C\uC704";
  static final String TICKET_FIELD_TARGET_VERSION = "\uB300\uC0C1 \uBC84\uC804";
  static final String TICKET_FIELD_PROGRESS_DECISION = "\uC9C4\uD589 \uD310\uC815";
  static final String TICKET_SECTION_DEPENDENCIES = "\uC758\uC874\uC131";
  static final String TICKET_SECTION_DECISIONS = "\uC9C8\uBB38/\uACB0\uC815 \uAE30\uB85D";
  static final String TICKET_NONE = "\uC5C6\uC74C";

  private static final Pattern TICKET_META_PATTERN = Pattern.compile("`([^`]+)`");
  private static final Pattern TICKET_FILENAME_PATTERN = Pattern.compile("^(TKT-\\d+)-([^-]+)-(.+)$");
  private static final String BOARD_RULES_HEADER = "## 보드 규칙";

  private final Path repoRoot;

  BoardMarkdownRepository(Path repoRoot) {
    this.repoRoot = repoRoot;
  }

  /** 현재 작업 폴더에서 위로 최대 6단계 올라가며 docs/tickets/board.md 가 있는 저장소 루트를 찾는다. */
  static Path locateRepoRoot() {
    Path current = Path.of("").toAbsolutePath().normalize();
    Path probe = current;
    for (int depth = 0; depth < 6 && probe != null; depth++) {
      if (Files.exists(probe.resolve("docs").resolve("tickets").resolve("board.md"))) {
        return probe;
      }
      probe = probe.getParent();
    }
    return null;
  }

  Path repoRoot() {
    return repoRoot;
  }

  boolean hasRoot() {
    return repoRoot != null;
  }

  private Path boardPath() {
    return repoRoot.resolve("docs").resolve("tickets").resolve("board.md");
  }

  boolean boardExists() {
    return Files.exists(boardPath());
  }

  /** board.md 를 읽어 상태별 티켓 요약 맵(상태 순서 고정)을 돌려준다. */
  Map<String, List<Map<String, Object>>> readBoardTickets() throws IOException {
    Map<String, List<Map<String, Object>>> ticketsByStatus = new LinkedHashMap<>();
    for (String status : STATUSES) {
      ticketsByStatus.put(status, new ArrayList<>());
    }

    String currentStatus = null;
    for (String rawLine : Files.readAllLines(boardPath(), StandardCharsets.UTF_8)) {
      String line = rawLine.trim();
      String header = sectionStatusOf(line);
      if (header != null) {
        currentStatus = header;
        continue;
      }

      if (currentStatus != null && line.startsWith("- `TKT-")) {
        ticketsByStatus.get(currentStatus).add(parseBoardTicket(line, currentStatus));
      }
    }
    return ticketsByStatus;
  }

  /** "## Backlog" 같은 보드 섹션 머리글이면 상태 키, 아니면 null. */
  private static String sectionStatusOf(String trimmedLine) {
    return switch (trimmedLine) {
      case "## Backlog" -> "backlog";
      case "## Started" -> "started";
      case "## Need Review" -> "need_review";
      case "## Finished" -> "finished";
      default -> null;
    };
  }

  String normalizeRelativePath(Path path) {
    return Text.relativePath(repoRoot, path);
  }

  private Map<String, Object> parseBoardTicket(String line, String status) {
    List<String> tokens = new ArrayList<>();
    Matcher matcher = TICKET_META_PATTERN.matcher(line);
    int titleStart = 0;
    while (matcher.find()) {
      tokens.add(matcher.group(1));
      titleStart = matcher.end();
    }

    String id = tokens.size() > 0 ? tokens.get(0) : "TKT-UNKNOWN";
    String priority = tokens.size() > 1 ? tokens.get(1) : "P?";
    String targetVersion = tokens.size() > 2 ? tokens.get(2) : "unknown";
    String progressDecision = tokens.size() > 3 ? tokens.get(3) : inferProgressDecision(status);
    String title = line.substring(Math.min(titleStart, line.length())).trim();

    Path ticketPath = locateTicketPath(id);
    Map<String, String> sections = ticketPath == null ? Map.of() : readTicketSections(ticketPath);
    String prerequisites = sections.getOrDefault("\uC120\uD589 \uC870\uAC74", "");

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("id", id);
    response.put("title", title);
    response.put("priority", priority);
    response.put("targetVersion", targetVersion);
    response.put("status", status);
    response.put("progressDecision", progressDecision);
    response.put("path", ticketPath == null ? "" : normalizeRelativePath(ticketPath));
    response.put("assignedWorker", "started".equals(status) ? "ion2-worker" : "");
    response.put("ownershipState", "started".equals(status) ? "worker-owned" : "queue-visible");
    response.put("dependencies", sections.getOrDefault("\uC758\uC874\uC131", prerequisites));
    response.put("prPreparationMemo", sections.getOrDefault("PR \uC900\uBE44 \uBA54\uBAA8", ""));
    response.put("goal", sections.getOrDefault("목표", ""));
    response.put("workItems", sections.getOrDefault("작업 내용", ""));
    response.put("scope", sections.getOrDefault("범위", ""));
    response.put("prerequisites", sections.getOrDefault("선행 조건", ""));
    response.put("questions", sections.getOrDefault("질문/결정 기록", ""));
    response.put("reviewMemo", sections.getOrDefault("검토 메모", ""));
    response.put("notes", sections.getOrDefault("Notes", ""));
    response.put("deliverables", sections.getOrDefault("작업자 산출물", ""));
    return response;
  }

  Map<String, String> readTicketSections(Path ticketPath) {
    try {
      Map<String, StringBuilder> buffers = new LinkedHashMap<>();
      String currentSection = null;
      for (String rawLine : Files.readAllLines(ticketPath, StandardCharsets.UTF_8)) {
        if (rawLine.startsWith("## ")) {
          currentSection = rawLine.substring(3).trim();
          buffers.putIfAbsent(currentSection, new StringBuilder());
          continue;
        }

        if (currentSection != null) {
          buffers.get(currentSection).append(rawLine).append(System.lineSeparator());
        }
      }

      Map<String, String> sections = new LinkedHashMap<>();
      for (Map.Entry<String, StringBuilder> entry : buffers.entrySet()) {
        sections.put(entry.getKey(), entry.getValue().toString().trim());
      }
      return sections;
    } catch (Exception ex) {
      return Map.of();
    }
  }

  Map<String, String> readTicketMetadata(Path ticketPath) {
    try {
      Map<String, String> metadata = new LinkedHashMap<>();
      boolean inMetadata = false;
      for (String rawLine : Files.readAllLines(ticketPath, StandardCharsets.UTF_8)) {
        String line = rawLine.trim();
        if (line.equals("## 메타데이터")) {
          inMetadata = true;
          continue;
        }
        if (inMetadata && line.startsWith("## ")) {
          break;
        }
        if (!inMetadata || !line.startsWith("- ") || !line.contains(":")) {
          continue;
        }

        String[] parts = line.substring(2).split(":", 2);
        metadata.put(parts[0].trim(), cleanBacktickValue(parts[1]));
      }
      return metadata;
    } catch (Exception ex) {
      return Map.of();
    }
  }

  private String cleanBacktickValue(String rawValue) {
    String value = rawValue == null ? "" : rawValue.trim();
    if (value.startsWith("`") && value.endsWith("`") && value.length() >= 2) {
      return value.substring(1, value.length() - 1).trim();
    }
    return value;
  }

  Path updateTicketMetadata(
      Path ticketPath,
      String targetVersion,
      String priority,
      String progressDecision,
      String dependencies) {
    try {
      List<String> lines = Files.readAllLines(ticketPath, StandardCharsets.UTF_8);
      List<String> updatedLines = replaceTicketMetadataValues(
          lines,
          Map.of(
              TICKET_FIELD_TARGET_VERSION, targetVersion,
              TICKET_FIELD_PRIORITY, priority,
              TICKET_FIELD_PROGRESS_DECISION, progressDecision));
      updatedLines = upsertTicketSection(
          updatedLines,
          TICKET_SECTION_DEPENDENCIES,
          dependencies,
          TICKET_SECTION_DECISIONS);

      Path nextPath = renameTicketPathForTargetVersion(ticketPath, targetVersion);
      writeUtf8BomDocument(nextPath, updatedLines);
      if (!nextPath.equals(ticketPath) && Files.exists(ticketPath)) {
        Files.delete(ticketPath);
      }
      return nextPath;
    } catch (ResponseStatusException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to update work ticket metadata");
    }
  }

  private List<String> replaceTicketMetadataValues(List<String> lines, Map<String, String> nextValues) {
    List<String> updated = new ArrayList<>();
    boolean inMetadata = false;
    for (String rawLine : lines) {
      String trimmed = rawLine.trim();
      if (trimmed.equals("## " + TICKET_METADATA_HEADER)) {
        inMetadata = true;
        updated.add(rawLine);
        continue;
      }
      if (inMetadata && trimmed.startsWith("## ")) {
        inMetadata = false;
      }

      if (inMetadata && trimmed.startsWith("- ") && trimmed.contains(":")) {
        String[] parts = trimmed.substring(2).split(":", 2);
        String key = parts[0].trim();
        if (nextValues.containsKey(key)) {
          String indent = rawLine.substring(0, Math.max(0, rawLine.indexOf('-')));
          updated.add(indent + "- " + key + ": `" + nextValues.get(key) + "`");
          continue;
        }
      }

      updated.add(rawLine);
    }
    return updated;
  }

  private List<String> upsertTicketSection(
      List<String> lines,
      String sectionTitle,
      String content,
      String insertBeforeTitle) {
    List<String> contentLines = splitTicketSectionContent(content);
    int sectionStart = -1;
    int sectionEnd = lines.size();
    int insertBeforeIndex = -1;

    for (int index = 0; index < lines.size(); index++) {
      String trimmed = lines.get(index).trim();
      if (trimmed.equals("## " + sectionTitle)) {
        sectionStart = index;
        continue;
      }
      if (trimmed.equals("## " + insertBeforeTitle) && insertBeforeIndex < 0) {
        insertBeforeIndex = index;
      }
      if (sectionStart >= 0 && index > sectionStart && trimmed.startsWith("## ")) {
        sectionEnd = index;
        break;
      }
    }

    List<String> rewritten = new ArrayList<>();
    if (sectionStart >= 0) {
      rewritten.addAll(lines.subList(0, sectionStart + 1));
      rewritten.add("");
      rewritten.addAll(contentLines);
      rewritten.add("");
      rewritten.addAll(lines.subList(sectionEnd, lines.size()));
      return rewritten;
    }

    int insertionIndex = insertBeforeIndex >= 0 ? insertBeforeIndex : lines.size();
    rewritten.addAll(lines.subList(0, insertionIndex));
    if (!rewritten.isEmpty() && !rewritten.get(rewritten.size() - 1).isBlank()) {
      rewritten.add("");
    }
    rewritten.add("## " + sectionTitle);
    rewritten.add("");
    rewritten.addAll(contentLines);
    rewritten.add("");
    rewritten.addAll(lines.subList(insertionIndex, lines.size()));
    return rewritten;
  }

  private List<String> splitTicketSectionContent(String content) {
    String normalized = normalizeText(content, TICKET_NONE).replace("\r\n", "\n").replace('\r', '\n').trim();
    if (normalized.isBlank()) {
      return List.of(TICKET_NONE);
    }
    return Arrays.asList(normalized.split("\n", -1));
  }

  private Path renameTicketPathForTargetVersion(Path ticketPath, String targetVersion) {
    String fileName = ticketPath.getFileName().toString();
    Matcher matcher = TICKET_FILENAME_PATTERN.matcher(fileName);
    if (!matcher.matches()) {
      return ticketPath;
    }
    String nextFileName = matcher.group(1) + "-" + targetVersion + "-" + matcher.group(3);
    return ticketPath.resolveSibling(nextFileName);
  }

  private void writeUtf8BomDocument(Path path, List<String> lines) {
    try {
      Files.createDirectories(path.getParent());
      List<String> normalizedLines = new ArrayList<>(lines);
      if (!normalizedLines.isEmpty()) {
        normalizedLines.set(0, normalizedLines.get(0).replace("\uFEFF", ""));
      }
      String content = String.join(System.lineSeparator(), normalizedLines);
      if (!content.endsWith(System.lineSeparator())) {
        content = content + System.lineSeparator();
      }
      Files.writeString(path, "\uFEFF" + content, StandardCharsets.UTF_8);
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to write UTF-8 BOM document");
    }
  }

  Path locateTicketPath(String ticketId) {
    if (repoRoot == null) {
      return null;
    }

    Path ticketsRoot = repoRoot.resolve("docs").resolve("tickets");
    for (String folder : STATUSES) {
      Path folderPath = ticketsRoot.resolve(folder);
      if (!Files.isDirectory(folderPath)) {
        continue;
      }
      try (var stream = Files.list(folderPath)) {
        Path match = stream
            .filter(path -> path.getFileName().toString().startsWith(ticketId))
            .findFirst()
            .orElse(null);
        if (match != null) {
          return match;
        }
      } catch (Exception ignored) {
        // Ignore one broken folder and keep scanning other statuses.
      }
    }
    return null;
  }

  Path moveTicket(String ticketId, Path ticketPath, String targetStatus) {
    updateTicketMetadataStatus(ticketPath, targetStatus);

    Path targetDirectory = ticketPath.getParent().getParent().resolve(targetStatus);
    Path targetPath = targetDirectory.resolve(ticketPath.getFileName());
    try {
      Files.createDirectories(targetDirectory);
      if (!ticketPath.equals(targetPath)) {
        Files.move(ticketPath, targetPath, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to move work ticket");
    }

    updateBoardTicketStatus(ticketId, targetStatus);
    return targetPath;
  }

  private void updateTicketMetadataStatus(Path ticketPath, String targetStatus) {
    try {
      List<String> lines = Files.readAllLines(ticketPath, StandardCharsets.UTF_8);
      List<String> updated = new ArrayList<>();
      for (String rawLine : lines) {
        String line = rawLine.trim();
        if (line.startsWith("- 상태:")) {
          String indent = rawLine.substring(0, Math.max(0, rawLine.indexOf('-')));
          updated.add(indent + "- 상태: `" + targetStatus + "`");
          continue;
        }
        updated.add(rawLine);
      }
      writeUtf8BomDocument(ticketPath, updated);
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to update work ticket metadata");
    }
  }

  private void updateBoardTicketStatus(String ticketId, String targetStatus) {
    if (repoRoot == null) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "repo root unavailable");
    }

    Path boardPath = repoRoot.resolve("docs").resolve("tickets").resolve("board.md");
    try {
      List<String> lines = Files.readAllLines(boardPath, StandardCharsets.UTF_8);
      Map<String, List<String>> sectionTickets = new LinkedHashMap<>();
      for (String status : STATUSES) {
        sectionTickets.put(status, new ArrayList<>());
      }

      int rulesIndex = lines.indexOf(BOARD_RULES_HEADER);
      if (rulesIndex < 0) {
        rulesIndex = lines.size();
      }

      String movingLine = null;
      String currentSection = null;
      for (int index = 0; index < rulesIndex; index++) {
        String trimmed = lines.get(index).trim();
        String header = sectionStatusOf(trimmed);
        if (header != null) {
          currentSection = header;
          continue;
        }

        if (currentSection != null && trimmed.startsWith("- `TKT-")) {
          if (trimmed.startsWith("- `" + ticketId + "`")) {
            movingLine = trimmed;
          } else {
            sectionTickets.get(currentSection).add(trimmed);
          }
        }
      }

      if (movingLine == null) {
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket line not found on board");
      }

      sectionTickets.get(targetStatus).add(0, movingLine);

      List<String> rewritten = new ArrayList<>();
      rewritten.add("# 티켓 보드");
      rewritten.add("");
      rewritten.add("## Backlog");
      rewritten.add("");
      rewritten.addAll(sectionTickets.get("backlog"));
      rewritten.add("");
      rewritten.add("## Started");
      rewritten.add("");
      rewritten.addAll(sectionTickets.get("started"));
      rewritten.add("");
      rewritten.add("## Need Review");
      rewritten.add("");
      rewritten.addAll(sectionTickets.get("need_review"));
      rewritten.add("");
      rewritten.add("## Finished");
      rewritten.add("");
      rewritten.addAll(sectionTickets.get("finished"));
      rewritten.add("");
      if (rulesIndex < lines.size()) {
        rewritten.addAll(lines.subList(rulesIndex, lines.size()));
      }

      writeUtf8BomDocument(boardPath, rewritten);
    } catch (ResponseStatusException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to update board.md");
    }
  }

  void updateBoardTicketMetadata(
      String ticketId,
      String priority,
      String targetVersion,
      String progressDecision) {
    if (repoRoot == null) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "repo root unavailable");
    }

    Path boardPath = repoRoot.resolve("docs").resolve("tickets").resolve("board.md");
    try {
      List<String> lines = Files.readAllLines(boardPath, StandardCharsets.UTF_8);
      int boardStartIndex = findTrimmedLineIndex(lines, "## Backlog");
      int rulesIndex = findTrimmedLineIndex(lines, BOARD_RULES_HEADER);
      if (boardStartIndex < 0) {
        throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "board sections unavailable");
      }
      if (rulesIndex < 0) {
        rulesIndex = lines.size();
      }

      Map<String, List<String>> sectionTickets = extractBoardSectionTickets(lines, boardStartIndex, rulesIndex);
      boolean updated = false;
      for (List<String> ticketLines : sectionTickets.values()) {
        for (int index = 0; index < ticketLines.size(); index++) {
          String line = ticketLines.get(index);
          if (!line.startsWith("- `" + ticketId + "`")) {
            continue;
          }
          ticketLines.set(index, rewriteBoardTicketLine(line, priority, targetVersion, progressDecision));
          updated = true;
        }
      }

      if (!updated) {
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket line not found on board");
      }

      writeUtf8BomDocument(boardPath, rebuildBoardLines(lines, boardStartIndex, rulesIndex, sectionTickets));
    } catch (ResponseStatusException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to update board metadata");
    }
  }

  private int findTrimmedLineIndex(List<String> lines, String target) {
    for (int index = 0; index < lines.size(); index++) {
      if (target.equals(lines.get(index).trim())) {
        return index;
      }
    }
    return -1;
  }

  private Map<String, List<String>> extractBoardSectionTickets(List<String> lines, int boardStartIndex, int rulesIndex) {
    Map<String, List<String>> sectionTickets = new LinkedHashMap<>();
    for (String status : STATUSES) {
      sectionTickets.put(status, new ArrayList<>());
    }

    String currentSection = null;
    for (int index = boardStartIndex; index < rulesIndex; index++) {
      String trimmed = lines.get(index).trim();
      String header = sectionStatusOf(trimmed);
      if (header != null) {
        currentSection = header;
        continue;
      }
      if (currentSection != null && trimmed.startsWith("- `TKT-")) {
        sectionTickets.get(currentSection).add(trimmed);
      }
    }
    return sectionTickets;
  }

  private String rewriteBoardTicketLine(
      String line,
      String priority,
      String targetVersion,
      String progressDecision) {
    List<String> tokens = new ArrayList<>();
    Matcher matcher = TICKET_META_PATTERN.matcher(line);
    int titleStart = 0;
    while (matcher.find()) {
      tokens.add(matcher.group(1));
      titleStart = matcher.end();
    }

    String id = tokens.size() > 0 ? tokens.get(0) : "TKT-UNKNOWN";
    String title = line.substring(Math.min(titleStart, line.length())).trim();
    return "- `" + id + "` `" + priority + "` `" + targetVersion + "` `" + progressDecision + "` " + title;
  }

  private List<String> rebuildBoardLines(
      List<String> originalLines,
      int boardStartIndex,
      int rulesIndex,
      Map<String, List<String>> sectionTickets) {
    List<String> rewritten = new ArrayList<>(originalLines.subList(0, boardStartIndex));
    if (!rewritten.isEmpty() && !rewritten.get(rewritten.size() - 1).isBlank()) {
      rewritten.add("");
    }
    appendBoardSection(rewritten, "Backlog", sectionTickets.get("backlog"));
    appendBoardSection(rewritten, "Started", sectionTickets.get("started"));
    appendBoardSection(rewritten, "Need Review", sectionTickets.get("need_review"));
    appendBoardSection(rewritten, "Finished", sectionTickets.get("finished"));
    if (rulesIndex < originalLines.size()) {
      rewritten.addAll(originalLines.subList(rulesIndex, originalLines.size()));
    }
    return rewritten;
  }

  private void appendBoardSection(List<String> lines, String title, List<String> ticketLines) {
    lines.add("## " + title);
    lines.add("");
    if (ticketLines != null) {
      lines.addAll(ticketLines);
    }
    lines.add("");
  }

  String inferStatusFromTicketPath(Path ticketPath) {
    String folder = ticketPath.getParent().getFileName().toString();
    return STATUSES.contains(folder) ? folder : "backlog";
  }

  private String inferProgressDecision(String status) {
    return "finished".equals(status) ? "완료" : "진행 가능";
  }
}
