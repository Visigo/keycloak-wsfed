# Using Maven 3.6 because non-HTTPS links (versions prior to 3.8.1 allowed users to connect to custom repositories using HTTP)
FROM maven:3.6-openjdk-11 as build

# Use UTU Nexus
COPY settings-nexus.xml /root/.m2/settings.xml

# Build cloudtrust-parent release
WORKDIR /usr/src/
ADD https://github.com/cloudtrust/cloudtrust-parent/archive/refs/heads/master.zip /usr/src/
RUN unzip /usr/src/master.zip
WORKDIR /usr/src/cloudtrust-parent-master
RUN mvn -DskipTests clean install

# Build wsfed
COPY keycloak-wsfed /usr/src/
WORKDIR /usr/src/keycloak-wsfed
RUN mvn clean install

# Create "jar image" for the docker parent projects
FROM busybox
COPY --from=build /usr/src/keycloak-wsfed/target/keycloak-wsfed-18.0.0.jar /keycloak-wsfed-18.0.0.jar
