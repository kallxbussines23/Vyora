package com.vyorasound.api;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.localization.Localization;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class VyoraExtractorApplication {
    public static void main(String[] args) {
        NewPipe.init(new HttpUrlConnectionDownloader(), new Localization("id", "ID"));
        SpringApplication.run(VyoraExtractorApplication.class, args);
    }
}
