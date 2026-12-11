CREATE TABLE tb_lista_desejos (
    id UUID PRIMARY KEY,
    usuario_id UUID NOT NULL REFERENCES tb_usuarios (id) ON DELETE CASCADE,
    nome VARCHAR(120) NOT NULL,
    valor_estimado NUMERIC(12, 2) NOT NULL,
    prioridade VARCHAR(10) NOT NULL,
    status VARCHAR(20) NOT NULL,
    observacao VARCHAR(255),
    data_criacao TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_desejos_valor_positivo CHECK (valor_estimado > 0),
    CONSTRAINT chk_desejos_prioridade CHECK (prioridade IN ('BAIXA', 'MEDIA', 'ALTA')),
    CONSTRAINT chk_desejos_status CHECK (status IN ('DESEJADO', 'COMPRADO', 'CANCELADO'))
);

CREATE INDEX idx_lista_desejos_usuario_status
    ON tb_lista_desejos (usuario_id, status);
