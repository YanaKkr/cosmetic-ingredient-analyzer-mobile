from pydantic_settings import BaseSettings

class Settings(BaseSettings):
    gemini_api_key: str = ""
    use_mock_ai: bool = False
    model_name: str = "gemini-3.5-flash-lite"

    class Config:
        env_file = ".env"

settings = Settings()
