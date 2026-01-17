package academy;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

/**
 * Lite-версия шаблона.
 *
 * Реализуйте:
 * - поиск файлов по локальным путям/глобам
 * - чтение логов, парсинг строк, сбор статистики
 * - запись отчёта в JSON
 */
@Command(
        name = "log-analyzer",
        version = "lite",
        mixinStandardHelpOptions = true,
        exitCodeOnInvalidInput = 2,
        exitCodeOnExecutionException = 1
)
public class Application implements Runnable {

    private static final String UNDEFINED_PARAMETER = "undefined";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
        .enable(SerializationFeature.INDENT_OUTPUT);

    @Option(
            names = {"-p", "--path"},
            required = true,
            arity = "1..*",
            description = "Path(s) or glob(s) to local NGINX log files (.txt/.log)."
    )
    private List<String> inputPaths;

    @Option(
            names = {"-o", "--output"},
            required = true,
            description = "Output report path (.json). Must not exist."
    )
    private Path output;

    public static void main(String[] args) {
        // Логирование входных параметров для проверки работоспособности black-box тестов
        debugArgs(Arrays.asList(args));

        int exitCode = new CommandLine(new Application()).execute(args);
        System.exit(exitCode);
    }

    @Override
    public void run() {
        // TODO: реализуйте логику по парсингу лог-файлов и генерации отчёта (Lite)
        // Требования описаны в README.md
        try {
            if (Files.exists(output)){
                System.out.println("error 1");
                System.exit(2);
            }
            Path parentDir = output.getParent();
            if (parentDir != null && !Files.exists(parentDir)){
                Files.createDirectories(parentDir);;
            }

//            if(!Files.isWritable(parentDir)){
//                System.out.println("error 2");
//                System.exit(2);
//            }

            if (!output.getFileName().toString().toLowerCase().endsWith(".json")){
                System.err.println("Выходной файл должен иметь расширение json");
                System.exit(2);
            }

            List<Path> logsFile = findLogsFile();

            System.out.println("Найдено файлов "+logsFile.size());
            for (Path path : logsFile){
                System.out.println(path.getFileName().toString());
            }

            Map<String, Integer> methods = new HashMap<>();
            Map<Integer, Long> statusCodes = new HashMap<>();
            Map<String, Integer> ips = new HashMap<>();
            Map<String, Long> urls = new HashMap<>();
            int invalidLines = 0;
            LocalDateTime[] dates = new LocalDateTime[2];

            Report processLogFiles = processLogFiles(logsFile,
                methods,statusCodes,ips,urls, invalidLines
               ,dates
            );

            writeReport(processLogFiles);



        } catch (IOException e) {
            throw new RuntimeException(e);
        }

    }

    // Note: нужно только для отладки, удалить в случае ненадобности
    @Deprecated(forRemoval = true)
    private static void debugArgs(List<String> args) {
        var argsPerParam = getArgumentsPerParameter(args);
        System.out.printf("Входные параметры программы: %s%n", argsPerParam);

        logPaths("Пути к лог-файлам", argsPerParam, "p", "path");
        logPaths("Путь к отчету", argsPerParam, "o", "output");
    }

    private static Map<String, List<String>> getArgumentsPerParameter(List<String> args) {
        var argsPerParameter = new HashMap<String, List<String>>();
        argsPerParameter.put(UNDEFINED_PARAMETER, new ArrayList<>());

        var queue = new ArrayDeque<>(args);
        String currentParameter = null;
        while (!queue.isEmpty()) {
            var element = queue.removeFirst();
            if (element.startsWith("-")) {
                currentParameter = element.startsWith("--") ? element.substring(2) : element.substring(1);
                argsPerParameter.putIfAbsent(currentParameter, new ArrayList<>());
            } else {
                argsPerParameter
                        .get(Optional.ofNullable(currentParameter).orElse(UNDEFINED_PARAMETER))
                        .add(element);
            }
        }

        return argsPerParameter;
    }

    private static void logPaths(String description, Map<String, List<String>> argsPerParam, String... params) {
        var paths = new ArrayList<String>();
        for (var param : params) {
            paths.addAll(argsPerParam.getOrDefault(param, List.of()));
        }
        System.out.printf(
                "%s: %s%n",
                description,
                paths.stream()
                        .map(it -> it.contains("*")
                                ? "glob: " + it
                                : "path: %s, exists: %s".formatted(it, Files.exists(Path.of(it))))
                        .collect(Collectors.joining(";")));
    }

    private  List<Path> findLogsFile() throws IOException {
        List<Path> files = new ArrayList<>();

        for (String pathSting: inputPaths){
            files = findFilesByPattern(pathSting);
            if (files.isEmpty()){
                System.err.println("не надены файлы");
                System.exit(2);
            }
        }

        return files.stream().distinct().collect(Collectors.toList());

    }

    private List<Path> findFilesByPattern(String pathPattern) throws IOException {
        List<Path> goodFiles = new ArrayList<>();

        if (pathPattern.contains("*") || pathPattern.contains("?") ||pathPattern.contains("[") || pathPattern.contains("]")) {
            int lastSlash = pathPattern.lastIndexOf('/');
            String filePattern = pathPattern.substring(lastSlash + 1);
            Path parentDir = Paths.get(".");

            if (!Files.exists(parentDir)){
                System.exit(2);
            }

            PathMatcher pathMatcher = FileSystems.getDefault()
                .getPathMatcher("glob:"+filePattern);

            List<Path> findFiles = new ArrayList<>();

            Files.walk(parentDir).forEach(
                path -> {
                    if (Files.isRegularFile(path)){
                        findFiles.add(path);
                    }
                }
            );

            for (Path file : findFiles){
                Path fileName = file.getFileName();

                if (pathMatcher.matches(fileName)) {
                    goodFiles.add(file);
                }
            }

        } else {
            Path pathByPattern = Paths.get(pathPattern);
            if (Files.isDirectory(pathByPattern)) {
                Files.walk(pathByPattern).forEach(
                    path -> {
                        if (Files.isRegularFile(path)) {
                            goodFiles.add(path);
                        }
                    });
            } else {
                goodFiles.add(pathByPattern);
            }

        }

        return filterByValidExtensions(goodFiles);

    }

    private List<Path> filterByValidExtensions(List<Path> files) {
        List<Path> validArray = new ArrayList<>();

        validArray = files.stream()
            .filter(f -> isValidExtension(f))
            .collect(Collectors.toUnmodifiableList());

        if (files.size() != validArray.size()) {
            System.err.println("Расширение не поддерживается");
            System.exit(2);
        }

        return validArray;

    }

    private boolean isValidExtension(Path path) {
        return path.getFileName().toString().toLowerCase().endsWith(".txt") ||
            path.getFileName().toString().toLowerCase().endsWith(".log");
    }

    private Report processLogFiles(List<Path> logfiles,
                                     Map<String, Integer> methods,
                                     Map<Integer, Long> statusCodes,
                                     Map<String, Integer> ips,
                                     Map<String, Long> urls,
                                     int invalidLines,
                                     LocalDateTime[] dates
    ) throws IOException {


       long totalRequestsCount = 0;
       long responseSize = 0;
       long maxResponseSize = 0;

       Map<String,Long> responseSizeInBytes = new HashMap<>();

       ArrayList<String> responseInByte = new ArrayList<>();
        for (Path file : logfiles) {

            BufferedReader reader = Files.newBufferedReader(file);
            String line;
            while ((line = reader.readLine()) != null) {
                try {
                    if (!line.isEmpty()) {
                        //93.180.71.3 - - [17/May/2015:08:05:32 +0000] "GET /downloads/product_1 HTTP/1.1" 304 0 "-" "Debian APT-HTTP/1.3 (0.8.16~exp12ubuntu10.21)"
                        String[] lines = line.split(" ");
                        if (lines.length < 1){
                            invalidLines++;
                            continue;
                        }
                        String ip = lines[0];
                        String dateTimeStr = lines[3].replace("[", "");
                        String method = lines[5].replaceAll("[^a-zA-Zа-яА-Я]", "");

                        String[] lines2 = line.split("\"");
                        String request = lines2[1];
                        totalRequestsCount++;
                        String response = lines2[2];

                        String[] requestParts = request.split(" ");
                        String url = requestParts[1];

                        String[] responseParts = response.trim().split(" ");
                        int statusCode = Integer.parseInt(responseParts[0]);
                        responseSize = responseSize + Integer.parseInt(responseParts[1]);

                        if (Integer.parseInt(responseParts[1]) > maxResponseSize){
                            maxResponseSize = Integer.parseInt(responseParts[1]);
                        }

                        methods.put(method, methods.getOrDefault(method, 0)+1);
                        statusCodes.put(statusCode, statusCodes.getOrDefault(statusCode, Long.valueOf(0))+1);
                        ips.put(ip, ips.getOrDefault(ip, 0)+1);
                        urls.put(url, urls.getOrDefault(url, Long.valueOf(0))+1);

                        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MMM/yyyy:HH:mm:ss", Locale.ENGLISH);
                        try {
                            LocalDateTime dateTime = LocalDateTime.parse(dateTimeStr,
                                formatter);

                            if (dates[0] == null || dateTime.isBefore(dates[0])) {
                                dates[0] = dateTime; // earliestRequest
                            }
                            if (dates[1] == null || dateTime.isAfter(dates[1])) {
                                dates[1] = dateTime;
                            }
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    }
                } catch (Exception e) {
                    invalidLines++;
                }
            }
        }

        long averageResponseSize = totalRequestsCount > 0 ?  responseSize / totalRequestsCount : 0;

        responseSizeInBytes.put("average", (long) Math.round(averageResponseSize));
        responseSizeInBytes.put("max", maxResponseSize);

        Report report = new Report(totalRequestsCount,
            responseSizeInBytes,
            statusCodes,
            getTopResources(urls,5)
            );
        return report;

    }

    private Map<String, Long> getTopResources(Map<String, Long> resources, int limit) {
        List<Map.Entry<String, Long>> list = new ArrayList<>(resources.entrySet());
        Collections.sort(list, new Comparator<Map.Entry<String, Long>>() {
            @Override
            public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                return Long.compare(b.getValue(), a.getValue());
            }
        });
        Map<String, Long> result = new HashMap<>();
        for (int i = 0; i < limit && i < list.size(); i++) {
            Map.Entry<String, Long> entry = list.get(i);
            result.put(entry.getKey(), entry.getValue());
        }

        return result;
    }

    private void writeReport(Report report) throws IOException {

        Map<String, Object> reportMap = new HashMap<>();
        reportMap.put("totalRequestsCount", report.totalRequestsCount);

        Map<String, Object> responseSize = new HashMap<>();
        reportMap.put("responseSizeInBytes", report.responseSizeInBytes);
        reportMap.put("responseCodes", report.responseCodes);
        reportMap.put("resources", report.topResources);

        // Записываем в файл
        try (BufferedWriter writer = Files.newBufferedWriter(output)) {
            OBJECT_MAPPER.writeValue(writer, report);
        }
    }

}
