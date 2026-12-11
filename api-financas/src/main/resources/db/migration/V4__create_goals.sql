CREATE TABLE tb_metas (
    id UUID PRIMARY KEY,
    usuario_id UUID NOT NULL REFERENCES tb_usuarios (id) ON DELETE CASCADE,
    nome VARCHAR(100) NOT NULL,
    valor_alvo NUMERIC(12, 2) NOT NULL,
    valor_atual NUMERIC(12, 2) NOT NULL DEFAULT 0,
    prazo DATE,
    status VARCHAR(20) NOT NULL,
    data_criacao TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_metas_valor_alvo_positivo CHECK (valor_alvo > 0),
    CONSTRAINT chk_metas_valor_atual_nao_negativo CHECK (valor_atual >= 0),
    CONSTRAINT chk_metas_status CHECK (status IN ('EM_ANDAMENTO', 'CONCLUIDA', 'CANCELADA'))
);

CREATE INDEX idx_metas_usuario_status
    ON tb_metas (usuario_id, status);
