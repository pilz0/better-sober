FROM gcr.io/oss-fuzz-base/base-builder-jvm@sha256:1a1805503fa45db9e633b267ed2dc3ec868162a3d36529ed65bbb80f929030c9

COPY . $SRC/better-sober
WORKDIR $SRC/better-sober
COPY .clusterfuzzlite/build.sh $SRC/
