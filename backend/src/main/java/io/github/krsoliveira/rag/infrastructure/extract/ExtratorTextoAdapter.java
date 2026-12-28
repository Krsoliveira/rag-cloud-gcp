package io.github.krsoliveira.rag.infrastructure.extract;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.model.BlocoExtraido;
import io.github.krsoliveira.rag.domain.model.TipoArquivo;
import io.github.krsoliveira.rag.domain.port.ExtratorTextoPort;
import io.github.krsoliveira.rag.domain.port.OcrPort;
import io.github.krsoliveira.rag.domain.port.OcrPort.PaginaExtraida;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

@Component
public class ExtratorTextoAdapter implements ExtratorTextoPort {

  private static final int PAGINAS_HEURISTICA = 5;
  private static final int MIN_CHARS_UTEIS_POR_PAGINA = 30;
  private static final int MAX_BYTES_DOCUMENT_XML = 15 * 1024 * 1024;
  private static final int BUFFER_SIZE = 8192;

  @Override
  public List<BlocoExtraido> extrair(TipoArquivo tipo, byte[] conteudo, OcrPort ocrPort) {
    return switch (tipo) {
      case PDF -> extrairPdf(conteudo, ocrPort);
      case DOCX -> extrairDocx(conteudo);
      case TXT, MD -> extrairTextoSimples(conteudo);
    };
  }

  private List<BlocoExtraido> extrairPdf(byte[] conteudo, OcrPort ocrPort) {
    try (PDDocument document = Loader.loadPDF(conteudo)) {
      int totalPaginas = document.getNumberOfPages();
      if (totalPaginas == 0) {
        return List.of();
      }

      if (ocrPort.usarLayoutPdf() || precisaOcr(document, totalPaginas)) {
        List<PaginaExtraida> paginasOcr = ocrPort.extrairTextoPdf(conteudo);
        List<BlocoExtraido> blocosOcr = new ArrayList<>();
        for (PaginaExtraida p : paginasOcr) {
          if (p.texto() != null && !p.texto().isBlank()) {
            blocosOcr.add(new BlocoExtraido(p.numeroPagina(), p.numeroPagina(), null, p.texto()));
          }
        }
        return blocosOcr;
      }

      PDFTextStripper stripper = new PDFTextStripper();
      List<BlocoExtraido> blocos = new ArrayList<>(totalPaginas);
      for (int pagina = 1; pagina <= totalPaginas; pagina++) {
        stripper.setStartPage(pagina);
        stripper.setEndPage(pagina);
        String texto = stripper.getText(document);
        if (texto != null && !texto.isBlank()) {
          blocos.add(new BlocoExtraido(pagina, pagina, null, texto));
        }
      }
      return blocos;
    } catch (IOException ex) {
      throw new ValidacaoDominioException(
          "pdf_corrompido", "Não foi possível ler o arquivo PDF enviado.");
    }
  }

  private boolean precisaOcr(PDDocument document, int totalPaginas) throws IOException {
    int amostra = Math.min(PAGINAS_HEURISTICA, totalPaginas);
    PDFTextStripper stripper = new PDFTextStripper();
    stripper.setStartPage(1);
    stripper.setEndPage(amostra);
    String texto = stripper.getText(document);
    long charsUteis =
        texto == null ? 0 : texto.codePoints().filter(Character::isLetterOrDigit).count();
    return (charsUteis / (double) amostra) < MIN_CHARS_UTEIS_POR_PAGINA;
  }

  private List<BlocoExtraido> extrairDocx(byte[] conteudo) {
    byte[] xmlBytes = lerDocumentXmlComLimite(conteudo);
    if (xmlBytes == null || xmlBytes.length == 0) {
      throw new ValidacaoDominioException(
          "docx_invalido", "Arquivo DOCX sem conteúdo word/document.xml.");
    }

    try {
      DocumentBuilderFactory factory = criarXmlFactorySegura();
      Document doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xmlBytes));
      NodeList bodyNodes = doc.getElementsByTagNameNS("*", "body");
      if (bodyNodes.getLength() == 0) {
        return List.of();
      }

      NodeList filhos = bodyNodes.item(0).getChildNodes();
      StringBuilder buffer = new StringBuilder();
      String secaoAtual = null;
      List<BlocoExtraido> blocos = new ArrayList<>();

      for (int i = 0; i < filhos.getLength(); i++) {
        Node no = filhos.item(i);
        if (!(no instanceof Element el)) {
          continue;
        }
        String local = localName(el);
        if ("p".equals(local)) {
          String texto = extrairTextoNo(el).trim();
          if (texto.isEmpty()) {
            continue;
          }
          String heading = detectarHeading(el);
          if (heading != null) {
            despejarBloco(blocos, secaoAtual, buffer);
            secaoAtual = texto;
          } else {
            if (!buffer.isEmpty()) {
              buffer.append("\n\n");
            }
            buffer.append(texto);
          }
        } else if ("tbl".equals(local)) {
          String tabelaMd = extrairTabelaMarkdown(el);
          if (!tabelaMd.isEmpty()) {
            if (!buffer.isEmpty()) {
              buffer.append("\n\n");
            }
            buffer.append(tabelaMd);
          }
        }
      }
      despejarBloco(blocos, secaoAtual, buffer);
      return blocos;
    } catch (ParserConfigurationException | SAXException | IOException ex) {
      throw new ValidacaoDominioException(
          "docx_corrompido", "Não foi possível processar o arquivo DOCX enviado.");
    }
  }

  private byte[] lerDocumentXmlComLimite(byte[] conteudo) {
    try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(conteudo))) {
      ZipEntry entry;
      while ((entry = zis.getNextEntry()) != null) {
        if ("word/document.xml".equals(entry.getName())) {
          ByteArrayOutputStream out = new ByteArrayOutputStream();
          byte[] buf = new byte[BUFFER_SIZE];
          int total = 0;
          int lidos;
          while ((lidos = zis.read(buf)) != -1) {
            total += lidos;
            if (total > MAX_BYTES_DOCUMENT_XML) {
              throw new ValidacaoDominioException(
                  "docx_excede_limite",
                  "Conteúdo descompactado do DOCX excede o limite de segurança.");
            }
            out.write(buf, 0, lidos);
          }
          return out.toByteArray();
        }
      }
      return null;
    } catch (IOException ex) {
      throw new ValidacaoDominioException(
          "docx_corrompido", "Não foi possível descompactar o arquivo DOCX enviado.");
    }
  }

  private DocumentBuilderFactory criarXmlFactorySegura() throws ParserConfigurationException {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    // Proteção estrita contra XXE (XML External Entity).
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
    factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
    factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
    factory.setXIncludeAware(false);
    factory.setExpandEntityReferences(false);
    return factory;
  }

  private String detectarHeading(Element paragrafo) {
    NodeList estilos = paragrafo.getElementsByTagNameNS("*", "pStyle");
    if (estilos.getLength() == 0) {
      return null;
    }
    Element estilo = (Element) estilos.item(0);
    String val = estilo.getAttribute("w:val");
    if (val == null || val.isBlank()) {
      val = estilo.getAttributeNS(estilo.getNamespaceURI(), "val");
    }
    if (val == null) {
      return null;
    }
    String lower = val.toLowerCase(Locale.ROOT);
    return lower.startsWith("heading") || lower.startsWith("titulo") || lower.startsWith("title")
        ? val
        : null;
  }

  private String extrairTabelaMarkdown(Element tbl) {
    NodeList linhas = tbl.getElementsByTagNameNS("*", "tr");
    StringBuilder md = new StringBuilder();
    for (int r = 0; r < linhas.getLength(); r++) {
      Element tr = (Element) linhas.item(r);
      NodeList celulas = tr.getElementsByTagNameNS("*", "tc");
      if (celulas.getLength() == 0) {
        continue;
      }
      md.append('|');
      for (int c = 0; c < celulas.getLength(); c++) {
        String txt = extrairTextoNo(celulas.item(c)).replace('\n', ' ').trim().replace("|", "\\|");
        md.append(' ').append(txt).append(" |");
      }
      md.append('\n');
      if (r == 0) {
        md.append('|');
        for (int c = 0; c < celulas.getLength(); c++) {
          md.append(" --- |");
        }
        md.append('\n');
      }
    }
    return md.toString().trim();
  }

  private String extrairTextoNo(Node node) {
    StringBuilder sb = new StringBuilder();
    NodeList filhos = node.getChildNodes();
    for (int i = 0; i < filhos.getLength(); i++) {
      Node filho = filhos.item(i);
      if (filho instanceof Element el && "t".equals(localName(el))) {
        sb.append(el.getTextContent());
      } else {
        sb.append(extrairTextoNo(filho));
      }
    }
    return sb.toString();
  }

  private void despejarBloco(List<BlocoExtraido> blocos, String secao, StringBuilder buffer) {
    if (!buffer.isEmpty()) {
      blocos.add(new BlocoExtraido(null, null, secao, buffer.toString()));
      buffer.setLength(0);
    }
  }

  private String localName(Element el) {
    String local = el.getLocalName();
    return local != null ? local : el.getTagName();
  }

  private List<BlocoExtraido> extrairTextoSimples(byte[] conteudo) {
    String texto = new String(conteudo, StandardCharsets.UTF_8);
    if (texto.isBlank()) {
      return List.of();
    }
    return List.of(new BlocoExtraido(null, null, null, texto));
  }
}
