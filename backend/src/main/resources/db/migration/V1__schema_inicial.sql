CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE usuarios (
    id UUID PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    nome VARCHAR(120) NOT NULL,
    senha_hash VARCHAR(255) NOT NULL,
    ativo BOOLEAN NOT NULL DEFAULT TRUE,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    atualizado_em TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_usuarios_email UNIQUE (email)
);

CREATE TABLE documentos (
    id UUID PRIMARY KEY,
    usuario_id UUID NOT NULL,
    nome_original VARCHAR(255) NOT NULL,
    categoria VARCHAR(64) NOT NULL DEFAULT 'geral',
    tipo_arquivo VARCHAR(16) NOT NULL,
    tamanho_bytes BIGINT NOT NULL,
    sha256 CHAR(64) NOT NULL,
    storage_uri VARCHAR(512) NOT NULL,
    status VARCHAR(24) NOT NULL,
    mensagem_erro VARCHAR(500),
    versao INT NOT NULL DEFAULT 1,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    atualizado_em TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_documentos_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios (id) ON DELETE CASCADE,
    CONSTRAINT ck_documentos_status
        CHECK (status IN ('AGUARDANDO', 'PROCESSANDO', 'INDEXADO', 'ERRO')),
    CONSTRAINT ck_documentos_tamanho
        CHECK (tamanho_bytes > 0),
    CONSTRAINT ck_documentos_tipo
        CHECK (tipo_arquivo IN ('PDF', 'DOCX', 'TXT', 'MD')),
    CONSTRAINT ck_documentos_versao
        CHECK (versao >= 1),
    CONSTRAINT uq_documentos_usuario_sha256
        UNIQUE (usuario_id, sha256)
);

CREATE INDEX idx_documentos_usuario_id ON documentos (usuario_id);
CREATE INDEX idx_documentos_usuario_categoria ON documentos (usuario_id, categoria);
CREATE INDEX idx_documentos_status ON documentos (status);

CREATE TABLE documento_chunks (
    id UUID PRIMARY KEY,
    documento_id UUID NOT NULL,
    usuario_id UUID NOT NULL,
    categoria VARCHAR(64) NOT NULL,
    chunk_index INT NOT NULL,
    pagina_inicio INT,
    pagina_fim INT,
    secao VARCHAR(255),
    conteudo TEXT NOT NULL,
    conteudo_hash CHAR(64) NOT NULL,
    token_count INT NOT NULL,
    embedding vector(768) NOT NULL,
    embedding_model_version VARCHAR(100) NOT NULL,
    busca_texto TSVECTOR GENERATED ALWAYS AS (
        to_tsvector('portuguese', coalesce(secao, '') || ' ' || conteudo)
    ) STORED,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_documento_chunks_documento
        FOREIGN KEY (documento_id) REFERENCES documentos (id) ON DELETE CASCADE,
    CONSTRAINT fk_documento_chunks_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios (id) ON DELETE CASCADE,
    CONSTRAINT ck_documento_chunks_index
        CHECK (chunk_index >= 0),
    CONSTRAINT ck_documento_chunks_tokens
        CHECK (token_count > 0),
    CONSTRAINT ck_documento_chunks_paginas
        CHECK (pagina_inicio IS NULL OR pagina_fim IS NULL OR pagina_fim >= pagina_inicio),
    CONSTRAINT uq_documento_chunks_doc_idx
        UNIQUE (documento_id, chunk_index)
);

CREATE INDEX idx_documento_chunks_documento_id ON documento_chunks (documento_id);
CREATE INDEX idx_documento_chunks_usuario_categoria ON documento_chunks (usuario_id, categoria);
CREATE INDEX idx_documento_chunks_model_version ON documento_chunks (embedding_model_version);
CREATE INDEX idx_documento_chunks_embedding_hnsw
    ON documento_chunks USING hnsw (embedding vector_cosine_ops)
    WITH (m = 16, ef_construction = 64);
CREATE INDEX idx_documento_chunks_busca_texto_gin
    ON documento_chunks USING gin (busca_texto);

CREATE TABLE conversas (
    id UUID PRIMARY KEY,
    usuario_id UUID NOT NULL,
    titulo VARCHAR(200) NOT NULL,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    atualizado_em TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_conversas_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios (id) ON DELETE CASCADE
);

CREATE INDEX idx_conversas_usuario_id ON conversas (usuario_id);

CREATE TABLE mensagens (
    id UUID PRIMARY KEY,
    conversa_id UUID NOT NULL,
    usuario_id UUID NOT NULL,
    papel VARCHAR(16) NOT NULL,
    conteudo TEXT NOT NULL,
    citacoes_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_mensagens_conversa
        FOREIGN KEY (conversa_id) REFERENCES conversas (id) ON DELETE CASCADE,
    CONSTRAINT fk_mensagens_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios (id) ON DELETE CASCADE,
    CONSTRAINT ck_mensagens_papel
        CHECK (papel IN ('USUARIO', 'ASSISTENTE'))
);

CREATE INDEX idx_mensagens_conversa_id ON mensagens (conversa_id);
CREATE INDEX idx_mensagens_usuario_id ON mensagens (usuario_id);
