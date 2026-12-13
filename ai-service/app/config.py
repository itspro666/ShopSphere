from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_prefix="AI_", extra="ignore")

    ollama_base_url: str = "http://host.docker.internal:11434"
    ollama_model: str = "qwen3:4b-instruct"
    ollama_keep_alive: str = "10m"
    ollama_num_predict: int = 256
    embedding_model: str = "nomic-embed-text"
    embedding_dimensions: int = 768
    vector_min_score: float = 0.42
    vector_strong_match_score: float = 0.58
    vision_model: str = ""
    ollama_timeout_seconds: float = 90.0
    vector_timeout_seconds: float = 45.0
    max_message_chars: int = 4000
    product_service_url: str = "http://product-service:8082"
    catalog_timeout_seconds: float = 8.0
    catalog_cache_seconds: int = 30
    qdrant_url: str = "http://qdrant:6333"
    qdrant_collection: str = "shopsphere_products"


settings = Settings()
