# Grup 2 (Auth Service) icin GECICI entegrasyon katmani.
#
# Grup 2'nin kodu GitHub'dan oldugu gibi alinir ("upstream"). Tek fark: kayit istegindeki "role" yok
# sayilir. Aksi halde POST /auth/register'a "role": "SYSTEM_ADMIN" yazan herkes yonetici oluyordu.
# User sinifi rol null ise STUDENT atar.
# Grup 2 bunu kendi reposunda duzeltince bu dosya silinip compose'da onlarin adresi kullanilabilir.
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app

COPY --from=upstream pom.xml mvnw ./
COPY --from=upstream .mvn .mvn
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

COPY --from=upstream src src
RUN f=src/main/java/com/campushub/auth_service/service/AuthService.java \
    && grep -q 'request\.getRole()' "$f" \
    && sed -i 's/request\.getRole()/null/' "$f" \
    && ./mvnw package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8002
ENTRYPOINT ["java", "-jar", "app.jar"]
