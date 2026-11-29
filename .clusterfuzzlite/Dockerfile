# Image in which ClusterFuzzLite builds the fuzz targets of fuzz/.
FROM gcr.io/oss-fuzz-base/base-builder-jvm@sha256:d72ff07bbaee712c847058889209a2f7abdb9caf5c10ceafedf8f61eda94abcc

# The image ships JDK 17 and the library needs 21: a pinned JDK 21 builds the targets
# and is copied next to them to run them.
ARG JDK_URL=https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jdk_x64_linux_hotspot_21.0.13.1_2.tar.gz
ARG JDK_SHA256=bb8a93f9ae6e7a693b2b721e85dbeff26ae1a77447985a8d7afcdd9c7cf6222e
RUN curl --fail --location --silent --show-error --output /tmp/jdk.tar.gz "$JDK_URL" \
 && echo "$JDK_SHA256  /tmp/jdk.tar.gz" | sha256sum --check \
 && mkdir /opt/jdk21 \
 && tar --extract --file /tmp/jdk.tar.gz --directory /opt/jdk21 --strip-components 1 \
 && rm /tmp/jdk.tar.gz

COPY . $SRC/result
WORKDIR $SRC/result
COPY .clusterfuzzlite/build.sh $SRC/
