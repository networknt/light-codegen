package com.networknt.codegen;

import tools.jackson.databind.node.ObjectNode;
import com.networknt.codegen.rest.OpenApiLightGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GeneratedBuildTest {
    @Test
    void multiModuleDependenciesUseDistinctCoordinatesAndManagedVersions(@TempDir Path output) throws Exception {
        var builder = DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder();
        var xpath = XPathFactory.newInstance().newXPath();
        for (String group : List.of("com.networknt", "org.example")) {
            ObjectNode config = (ObjectNode) Generator.jsonMapper.readTree(getClass().getResourceAsStream("/configKafka.json"));
            config.put("groupId", group);
            config.put("multipleModule", true);
            config.put("buildMaven", true);
            Path dir = output.resolve(group);
            new OpenApiLightGenerator().generate(dir.toString(),
                    Generator.yamlMapper.readTree(getClass().getResourceAsStream("/openapi.yaml")), config);

            var parent = builder.parse(dir.resolve("pom.xml").toFile());
            String managed = "/project/dependencyManagement/dependencies/dependency";
            assertEquals("0", xpath.evaluate("count(" + managed + "[not(version)])", parent));
            assertEquals("import", xpath.evaluate(managed + "[artifactId='jackson-bom']/scope", parent));
            String prefix = group.equals("com.networknt") ? config.get("artifactId").textValue() + "-" : "";
            for (String module : List.of("server", "service", "client")) {
                var child = builder.parse(dir.resolve(module + "/pom.xml").toFile());
                assertEquals(prefix + module, xpath.evaluate("/project/artifactId", child));
                assertEquals("${project.version}", xpath.evaluate(managed + "[artifactId='" + prefix + module
                        + "' and groupId='" + group + "']/version", parent));
            }
            var server = builder.parse(dir.resolve("server/pom.xml").toFile());
            String deps = "/project/dependencies/dependency";
            assertEquals("${version.light-4j}", xpath.evaluate(deps + "[artifactId='cache-explorer']/version", server));
            assertEquals(group, xpath.evaluate(deps + "[artifactId='" + prefix + "service']/groupId", server));
            assertEquals("server", xpath.evaluate("/project/build/finalName", server));
        }
    }
}
