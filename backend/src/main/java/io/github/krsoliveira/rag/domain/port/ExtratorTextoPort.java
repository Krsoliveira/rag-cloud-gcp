package io.github.krsoliveira.rag.domain.port;

import io.github.krsoliveira.rag.domain.model.BlocoExtraido;
import io.github.krsoliveira.rag.domain.model.TipoArquivo;
import java.util.List;

public interface ExtratorTextoPort {

  List<BlocoExtraido> extrair(TipoArquivo tipo, byte[] conteudo, OcrPort ocrPort);
}
