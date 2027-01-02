package com.example.cognitive

import com.example.model.DynamicSkillModule

/**
 * Dynamic Skill System (DSS) defining all 10 modular core skills with explicit
 * capabilities, tools, permissions, and runtime enable/disable control.
 */
object DynamicSkillSystem {

    val initialModules: List<DynamicSkillModule> = listOf(
        DynamicSkillModule(
            id = "conversation",
            codeName = "CONVERSATION",
            title = "Conversação Híbrida",
            description = "Diálogo natural e contínuo em texto e voz com alternância online/offline.",
            capabilities = listOf("Streaming", "Voz STT/TTS", "Continuidade contextual"),
            tools = listOf("Gemini AI Logic", "VoiceController", "OfflineAdapter"),
            requiredPermissions = listOf("RECORD_AUDIO (opcional)")
        ),
        DynamicSkillModule(
            id = "memory",
            codeName = "MEMORY",
            title = "Memória Cognitiva (HCMS)",
            description = "Armazena histórico completo compactado, consolida fatos e recupera apenas o contexto relevante.",
            capabilities = listOf("Compactação GZIP", "Deduplicação SHA-256", "Recuperação seletiva", "Export/Import JSON"),
            tools = listOf("Room v3 CLMD", "MemoryCompression", "MemoryBackupManager"),
            requiredPermissions = listOf("Armazenamento interno / SAF")
        ),
        DynamicSkillModule(
            id = "personality",
            codeName = "PERSONALITY",
            title = "Personalidade Adaptativa (APE)",
            description = "Evolui gradualmente tom, formalidade, humor, profundidade e estilo técnico com controle total do usuário.",
            capabilities = listOf("Adaptação gradual", "Perfil persistente", "Redefinição instantânea"),
            tools = listOf("AdaptivePersonalityEngine", "DataStore"),
            requiredPermissions = listOf("Nenhuma")
        ),
        DynamicSkillModule(
            id = "web_search",
            codeName = "WEB_SEARCH",
            title = "Acesso Inteligente à Web (IWAS)",
            description = "Pesquisa fontes públicas verificadas, notícias, previsão do tempo e cotações quando conectado.",
            capabilities = listOf("Google Search Grounding", "RSS/APIs públicas", "Links verificados"),
            tools = listOf("LiveWebSearchClient", "ConnectivityOrchestrator"),
            requiredPermissions = listOf("INTERNET", "ACCESS_NETWORK_STATE")
        ),
        DynamicSkillModule(
            id = "offline_knowledge",
            codeName = "OFFLINE_KNOWLEDGE",
            title = "Conhecimento Offline (WKCE/OIM)",
            description = "Consolida conhecimento web para consulta offline e gerencia metadados de modelos locais.",
            capabilities = listOf("Cache estruturado", "Detecção de desatualização", "Perfil RAM/CPU/Armazenamento"),
            tools = listOf("WebKnowledgeEngine", "OfflineIntelligenceEngine"),
            requiredPermissions = listOf("SAF (para selecionar modelo local)")
        ),
        DynamicSkillModule(
            id = "programming",
            codeName = "PROGRAMMING",
            title = "Desenvolvimento de Código (AIDE)",
            description = "Suporte a Kotlin, Java, Python, JS, TS, HTML, CSS, JSON e SQL com análise estática real.",
            capabilities = listOf("Detecção de linguagem", "Validação JSON real", "Análise de riscos SQL/segredos", "Checagem de delimitadores"),
            tools = listOf("AiDevelopmentEngine"),
            requiredPermissions = listOf("Sandbox interno isolado")
        ),
        DynamicSkillModule(
            id = "file_analysis",
            codeName = "FILE_ANALYSIS",
            title = "Análise de Arquivos",
            description = "Leitura, criação e edição segura de arquivos dentro do sandbox isolado de cada projeto.",
            capabilities = listOf("Proteção contra path traversal", "Métricas de linha/tamanho", "Edição supervisionada"),
            tools = listOf("SandboxFileManager"),
            requiredPermissions = listOf("Sandbox interno isolado")
        ),
        DynamicSkillModule(
            id = "task_planning",
            codeName = "TASK_PLANNING",
            title = "Planejamento Autônomo (ATEE)",
            description = "Executa planos em fases: Planejamento, Execução, Verificação, Correção e Conclusão.",
            capabilities = listOf("Verificação real", "Bloqueio de ações sensíveis", "Log auditável"),
            tools = listOf("AutonomousTaskEngine"),
            requiredPermissions = listOf("Confirmação do usuário para ações críticas")
        ),
        DynamicSkillModule(
            id = "project_management",
            codeName = "PROJECT_MANAGEMENT",
            title = "Gestão de Projetos",
            description = "Organiza projetos técnicos, linguagens, notas, arquivos locais e histórico de execução.",
            capabilities = listOf("CRUD Room", "Vínculo com memória ativa", "Backup integrado"),
            tools = listOf("AssistantProjectDao"),
            requiredPermissions = listOf("Armazenamento interno")
        ),
        DynamicSkillModule(
            id = "self_improvement",
            codeName = "SELF_IMPROVEMENT",
            title = "Autoaperfeiçoamento (SIA)",
            description = "Analisa diagnósticos, propõe evoluções estruturadas, executa autotestes e permite rollback.",
            capabilities = listOf("Propostas com IA", "Autoteste determinístico", "Autorização explícita", "Rollback"),
            tools = listOf("SystemMaintenanceEngine", "SkillEvolutionDao"),
            requiredPermissions = listOf("Autorização do usuário obrigatória")
        )
    )
}
