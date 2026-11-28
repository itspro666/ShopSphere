# Build the executable JARs on the host with `mvn clean verify` first.
# This keeps image creation fast and avoids downloading Maven dependencies
# again inside each Docker build (important on slower or restricted networks).
FROM eclipse-temurin:21-jre
ARG MODULE
ENV JAVA_TOOL_OPTIONS="-Xms64m -Xmx512m -XX:+UseSerialGC -Dfile.encoding=UTF-8"
WORKDIR /app
COPY ${MODULE}/target/${MODULE}-2.0.0.jar /app/app.jar
RUN mkdir -p /data/product-media && chown -R 10001:10001 /data/product-media
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
