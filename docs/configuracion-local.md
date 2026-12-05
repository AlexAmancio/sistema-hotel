# Configuración local

1. Copia `.env.example` como `.env` y completa los valores. El archivo `.env` no se sube al repositorio.
2. Crea el usuario de base de datos de la aplicación con `./scripts/crear-usuario-bd.sh`.
3. Arranca la aplicación con `./mvnw spring-boot:run`.

Nunca subas tokens, contraseñas ni claves al repositorio.
