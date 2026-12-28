package com.networknt.codegen.hybrid;

import com.networknt.codegen.Generator;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HybridRepositoryTest {
    @Test
    void avroKafkaProjectsDisableJitPack(@TempDir Path output) throws Exception {
        ObjectNode server = (ObjectNode) Generator.jsonMapper.readTree(getClass().getResourceAsStream("/serverConfig.json"));
        ObjectNode service = (ObjectNode) Generator.yamlMapper.readTree(getClass().getResourceAsStream("/service.yaml"));
        for (ObjectNode config : List.of(server, service)) {
            config.put("supportAvro", true);
            config.put("kafkaProducer", true);
        }

        Path serverDir = output.resolve("server");
        Path serviceDir = output.resolve("service");
        new HybridServerGenerator().generate(serverDir.toString(), null, server);
        new HybridServiceGenerator().generate(serviceDir.toString(),
                Generator.yamlMapper.readTree(getClass().getResourceAsStream("/spec.yaml")), service);

        var xpath = XPathFactory.newInstance().newXPath();
        for (Path dir : List.of(serverDir, serviceDir)) {
            var pom = DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder()
                    .parse(dir.resolve("pom.xml").toFile());
            String repos = "/project/repositories/repository";
            assertEquals("https://central.sonatype.com/repository/maven-snapshots/",
                    xpath.evaluate(repos + "[snapshots/enabled='true' and releases/enabled='false']/url", pom));
            String repository = repos + "[id='jitpack.io']";
            assertEquals("false", xpath.evaluate(repository + "/releases/enabled", pom), dir.toString());
            assertEquals("false", xpath.evaluate(repository + "/snapshots/enabled", pom), dir.toString());
        }
    }
}
