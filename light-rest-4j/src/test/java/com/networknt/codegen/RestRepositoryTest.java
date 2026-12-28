package com.networknt.codegen;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.codegen.rest.OpenApiLightGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RestRepositoryTest {
    private static final String SNAPSHOTS = "https://central.sonatype.com/repository/maven-snapshots/";
    private static final String CONFLUENT = "https://packages.confluent.io/maven/";

    @Test
    void avroBuildsUseCurrentRepositories(@TempDir Path output) throws Exception {
        var xpath = XPathFactory.newInstance().newXPath();
        for (boolean multi : List.of(false, true)) {
            Path maven = output.resolve(multi ? "parent" : "single");
            generate(maven, multi, true);
            var pom = DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder()
                    .parse(maven.resolve("pom.xml").toFile());
            String repos = "/project/repositories/repository";
            assertEquals(SNAPSHOTS, xpath.evaluate(repos + "[snapshots/enabled='true' and releases/enabled='false']/url", pom));
            assertEquals(CONFLUENT, xpath.evaluate(repos + "[id='confluent']/url", pom));
            assertEquals("false", xpath.evaluate(repos + "[id='jitpack.io']/releases/enabled", pom));
            assertEquals("false", xpath.evaluate(repos + "[id='jitpack.io']/snapshots/enabled", pom));

            Path gradle = output.resolve(multi ? "gradle-parent" : "gradle-single");
            generate(gradle, multi, false);
            String script = Files.readString(gradle.resolve("build.gradle.kts"));
            assertTrue(script.contains(SNAPSHOTS));
            assertTrue(script.contains(CONFLUENT));
        }
    }

    private void generate(Path dir, boolean multi, boolean maven) throws Exception {
        ObjectNode config = (ObjectNode) Generator.jsonMapper.readTree(getClass().getResourceAsStream("/configKafka.json"));
        config.put("multipleModule", multi);
        config.put("buildMaven", maven);
        var model = Generator.yamlMapper.readTree(getClass().getResourceAsStream("/openapi.yaml"));
        new OpenApiLightGenerator().generate(dir.toString(), model, config);
    }
}
