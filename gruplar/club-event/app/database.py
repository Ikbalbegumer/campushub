import os
from sqlalchemy import create_engine, event
from sqlalchemy.engine import Engine
from sqlalchemy.orm import sessionmaker, declarative_base


def normalize_url(url: str) -> str:
    """Render gibi saglayicilar "postgres://" verir; SQLAlchemy 2 sadece "postgresql://" kabul eder."""
    if url.startswith("postgres://"):
        return "postgresql://" + url.removeprefix("postgres://")
    return url


DATABASE_URL = normalize_url(os.getenv("DATABASE_URL", "sqlite:///./campushub_events.db"))

if DATABASE_URL.startswith("sqlite"):
    engine_options = {"connect_args": {"check_same_thread": False}}
else:
    # pre_ping: veritabani yeniden baslarsa kopmus baglanti yerine yenisi acilir
    engine_options = {"pool_size": 10, "max_overflow": 10, "pool_pre_ping": True}

engine = create_engine(DATABASE_URL, **engine_options)

# SQLite kullanıldığında Foreign Key kısıtlamalarını aktif et
@event.listens_for(Engine, "connect")
def set_sqlite_pragma(dbapi_connection, connection_record):
    if DATABASE_URL.startswith("sqlite"):
        cursor = dbapi_connection.cursor()
        cursor.execute("PRAGMA foreign_keys=ON")
        cursor.close()

SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)
Base = declarative_base()

def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def to_response(db, schema, data):
    """ORM nesnelerini cevap semasina cevirir ve veritabani baglantisini hemen birakir.

    Baglanti get_db'nin sonuna kadar tutulsaydi FastAPI cevabi hazirlarken de mesgul kalirdi. Cok sayida
    eszamanli istekte butun thread'ler bos baglanti, baglantiyi tutan istekler de bos thread bekler ve
    istekler zaman asimina duserdi.
    """
    if isinstance(data, list):
        result = [schema.model_validate(item) for item in data]
    else:
        result = schema.model_validate(data)
    db.close()
    return result
