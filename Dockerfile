# Stage 1: Build da aplicação utilizando a imagem oficial Maven 3.9 + Eclipse Temurin 25 (reaproveitada do cache do Kiri)
FROM maven:3.9-eclipse-temurin-25 AS builder

# Define o diretório de trabalho para compilação e empacotamento
WORKDIR /app

# Copia primeiro apenas o pom.xml para aproveitar o cache de camadas das dependências Maven
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copia o código-fonte e empacota o arquivo WAR (testes são executados no ciclo mvn clean verify)
COPY src ./src
RUN mvn package -DskipTests -B

# Stage 2: Imagem enxuta de runtime com Apache Tomcat 11 + JRE 25 (reaproveitada do cache do Kiri)
FROM tomcat:11-jre25

# Remove as aplicações padrão do Tomcat para manter o container limpo e seguro
RUN rm -rf /usr/local/tomcat/webapps/*

# Copia o WAR gerado preservando o context path /progressbar-jsf
COPY --from=builder /app/target/progressbar-jsf.war /usr/local/tomcat/webapps/progressbar-jsf.war

# Expõe a porta HTTP padrão do Apache Tomcat
EXPOSE 8080

# Inicia o Apache Tomcat em primeiro plano
CMD ["catalina.sh", "run"]
