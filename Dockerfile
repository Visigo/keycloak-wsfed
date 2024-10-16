#FROM registry.gitlab-ext.utu.fi/iam/keycloak/cloudtrust-parent:latest as build
FROM cloudtrust-parent

# Build wsfed
COPY settings.xml /usr/share/maven/conf/settings.xml
COPY . /usr/src/
WORKDIR /usr/src/keycloak-wsfed
RUN mvn -U clean install

# Create "jar image" for the docker parent projects
FROM busybox
COPY --from=build /usr/src/keycloak-wsfed/target/*.jar /
