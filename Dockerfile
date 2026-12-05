# Zero third-party dependencies: the only pinned input is the JDK image (exact tag).
FROM eclipse-temurin:21.0.5_11-jdk-jammy
RUN apt-get update -qq && apt-get install -y -qq --no-install-recommends make && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY . .
CMD ["make", "run"]
