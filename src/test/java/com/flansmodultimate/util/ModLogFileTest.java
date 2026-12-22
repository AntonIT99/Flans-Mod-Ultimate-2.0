package com.flansmodultimate.util;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.builder.api.ConfigurationBuilderFactory;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ModLogFileTest
{
    @TempDir
    Path logDirectory;

    @ParameterizedTest
    @CsvSource({"INFO, false", "DEBUG, true"})
    void respectsRootLevelWhileKeepingTheDedicatedDebugLog(String rootLevel, boolean expectDebugInRootLog) throws Exception
    {
        String modId = "flansmodultimate";
        Path rootLog = logDirectory.resolve("root.log");
        var builder = ConfigurationBuilderFactory.newConfigurationBuilder();
        builder.add(builder.newAppender("RootOutput", "File")
            .addAttribute("fileName", rootLog.toString())
            .add(builder.newLayout("PatternLayout").addAttribute("pattern", "%msg%n")));
        builder.add(builder.newRootLogger(Level.valueOf(rootLevel)).add(builder.newAppenderRef("RootOutput")));

        try (LoggerContext context = new LoggerContext("mod-log-file-test"))
        {
            context.start(builder.build());
            ModLogFile.initialize(context, logDirectory, modId);
            var logger = context.getLogger(FlansLog.LOGGER_NAME);
            logger.info("info message");
            logger.debug("debug message");
            logger.trace("trace message");
        }

        String rootOutput = Files.readString(rootLog);
        assertTrue(rootOutput.contains("info message"));
        assertEquals(expectDebugInRootLog, rootOutput.contains("debug message"));
        assertFalse(rootOutput.contains("trace message"));

        String debugOutput = Files.readString(logDirectory.resolve(modId + "-debug.log"));
        assertTrue(debugOutput.contains("debug message"));
        assertTrue(debugOutput.contains("trace message"));
        assertFalse(debugOutput.contains("info message"));
    }
}
