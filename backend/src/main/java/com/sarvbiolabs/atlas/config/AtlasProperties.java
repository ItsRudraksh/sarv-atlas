package com.sarvbiolabs.atlas.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "atlas")
public class AtlasProperties {

    private Storage storage = new Storage();
    private Bootstrap bootstrap = new Bootstrap();
    private Upload upload = new Upload();

    public Storage getStorage() {
        return storage;
    }

    public void setStorage(Storage storage) {
        this.storage = storage;
    }

    public Bootstrap getBootstrap() {
        return bootstrap;
    }

    public void setBootstrap(Bootstrap bootstrap) {
        this.bootstrap = bootstrap;
    }

    public Upload getUpload() {
        return upload;
    }

    public void setUpload(Upload upload) {
        this.upload = upload;
    }

    public static class Storage {
        private String dir = "./data/storage";

        public String getDir() {
            return dir;
        }

        public void setDir(String dir) {
            this.dir = dir;
        }
    }

    public static class Upload {
        private long maxFileSizeBytes = 250L * 1024L * 1024L;
        private List<String> allowedExtensions = new ArrayList<>(List.of(".xlsx", ".xlsm", ".csv"));
        private int maxBatchFiles = 10;
        private int maxTotalWorkbooks = 50;

        public long getMaxFileSizeBytes() {
            return maxFileSizeBytes;
        }

        public void setMaxFileSizeBytes(long maxFileSizeBytes) {
            this.maxFileSizeBytes = maxFileSizeBytes;
        }

        public List<String> getAllowedExtensions() {
            return allowedExtensions;
        }

        public void setAllowedExtensions(List<String> allowedExtensions) {
            this.allowedExtensions = allowedExtensions;
        }

        public int getMaxBatchFiles() {
            return maxBatchFiles;
        }

        public void setMaxBatchFiles(int maxBatchFiles) {
            this.maxBatchFiles = maxBatchFiles;
        }

        public int getMaxTotalWorkbooks() {
            return maxTotalWorkbooks;
        }

        public void setMaxTotalWorkbooks(int maxTotalWorkbooks) {
            this.maxTotalWorkbooks = maxTotalWorkbooks;
        }
    }

    public static class Bootstrap {
        private String rudrakshPassword = "";
        private String gautamPassword = "";
        private String abhishekPassword = "";

        public String getRudrakshPassword() {
            return rudrakshPassword;
        }

        public void setRudrakshPassword(String rudrakshPassword) {
            this.rudrakshPassword = rudrakshPassword;
        }

        public String getGautamPassword() {
            return gautamPassword;
        }

        public void setGautamPassword(String gautamPassword) {
            this.gautamPassword = gautamPassword;
        }

        public String getAbhishekPassword() {
            return abhishekPassword;
        }

        public void setAbhishekPassword(String abhishekPassword) {
            this.abhishekPassword = abhishekPassword;
        }
    }
}
