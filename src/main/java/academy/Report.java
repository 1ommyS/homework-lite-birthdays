package academy;

import java.util.Map;

public class Report {
    public long totalRequestsCount;
    public Map<String,Long> responseSizeInBytes;
    public Map<Integer, Long> responseCodes;
    public Map<String, Long> topResources;

    public Report(long totalRequestsCount, Map<String,Long> responseSizeInBytes, Map<Integer, Long> responseCodes, Map<String, Long> topResources) {
        this.totalRequestsCount = totalRequestsCount;
        this.responseSizeInBytes = responseSizeInBytes;
        this.responseCodes = responseCodes;
        this.topResources = topResources;
    }
}
