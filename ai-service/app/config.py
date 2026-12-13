from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_prefix="AI_", extra="ignore")

    ollama_base_url: str = "http://host.docker.internal:11434"
    ollama_model: str = "qwen3:4b-instruct"
    vision_model: str = ""
    ollama_timeout_seconds: float = 90.0
    max_message_chars: int = 4000
    product_service_url: str = "http://product-service:8082"
    catalog_timeout_seconds: float = 8.0
    catalog_cache_seconds: int = 30


settings = Settings()
