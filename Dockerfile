# Using Maven 3.6 because non-HTTPS links (versions prior to 3.8.1 allowed users to connect to custom repositories using HTTP)
FROM cloudtrust-parent:latest as build

# Build wsfed
COPY settings.xml /usr/share/maven/conf/settings.xml
COPY . /usr/src/
WORKDIR /usr/src/keycloak-wsfed
RUN mvn -U clean install

# Create "jar image" for the docker parent projects
FROM busybox
COPY --from=build /usr/src/keycloak-wsfed/target/*.jar /
