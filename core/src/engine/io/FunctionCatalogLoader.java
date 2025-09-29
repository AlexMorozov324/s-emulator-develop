package engine.io;

import engine.program.SProgram;
import engine.program.SProgramImpl;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.Transformer;
import javax.xml.transform.OutputKeys;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.w3c.dom.Node;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;


public final class FunctionCatalogLoader {


    public Map<String, SProgram> load(Path xmlPath) throws Exception {
        try (FileInputStream fis = new FileInputStream(xmlPath.toFile())) {
            return load(fis);
        }
    }

    public Map<String, SProgram> load(InputStream xmlStream) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(false);
        f.setIgnoringElementContentWhitespace(true);
        DocumentBuilder b = f.newDocumentBuilder();
        Document doc = b.parse(xmlStream);
        doc.getDocumentElement().normalize();

        NodeList fnBlocks = doc.getElementsByTagName("S-Functions");
        if (fnBlocks == null || fnBlocks.getLength() == 0) {
            return Map.of();
        }

        Map<String, SProgram> out = new LinkedHashMap<>();
        XmlProgramParserJaxb parser = new XmlProgramParserJaxb();

        NodeList functions = ((Element) fnBlocks.item(0)).getElementsByTagName("S-Function");
        for (int i = 0; i < functions.getLength(); i++) {
            Node fnNode = functions.item(i);
            if (fnNode.getNodeType() != Node.ELEMENT_NODE) continue;
            Element fnEl = (Element) fnNode;

            String name = fnEl.getAttribute("name");
            if (name == null || name.trim().isEmpty()) continue;

            NodeList insBlocks = fnEl.getElementsByTagName("S-Instructions");
            if (insBlocks == null || insBlocks.getLength() == 0) continue;

            Element sIns = (Element) insBlocks.item(0);

            String miniXml = buildMiniProgramXml(name, sIns);

            try (ByteArrayInputStream miniIn = new ByteArrayInputStream(miniXml.getBytes(StandardCharsets.UTF_8))) {
                SProgram p = parser.parse(miniIn);
                p = new SProgramImpl(p.name(), p.instructions(), Map.of());
                p.validate();
                out.put(name, p);
            }
        }

        return out;
    }

    private static String buildMiniProgramXml(String name, Element sInstructionsElement) throws Exception {
        String sInstructionsXml = nodeToString(sInstructionsElement);

        StringBuilder sb = new StringBuilder(2048);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<S-Program name=\"").append(escapeXml(name)).append("\">");
        sb.append("\n").append(sInstructionsXml).append("\n");
        sb.append("</S-Program>");
        return sb.toString();
    }

 
    private static String nodeToString(Node node) throws Exception {
        TransformerFactory tf = TransformerFactory.newInstance();
        Transformer t = tf.newTransformer();
        t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        t.setOutputProperty(OutputKeys.INDENT, "no");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        t.transform(new DOMSource(node), new StreamResult(out));
        return out.toString(StandardCharsets.UTF_8);
    }

    private static String escapeXml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;").replace("'", "&apos;");
    }
}
