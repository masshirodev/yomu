#!/bin/sh
# Builds yomu's image here from origin/main and starts it on the VPS (README,
# "Deployment"). For while the VPS can't build it: compose's additional_contexts
# need Docker's buildx plugin there.
#
# Built from clean exports, never from this working tree, whose data/ and .env
# would otherwise go into the build. The image it replaces stays on the VPS as
# yomu-app:previous.
set -eu
cd "$(dirname "$0")/.."

HOST=${YOMU_DEPLOY_SSH:-vps}
WORK=$(mktemp -d "$HOME/.cache/yomu-image.XXXXXX")
trap 'rm -rf "$WORK"' EXIT

for repo in yomu kotoba; do
	from=.
	[ "$repo" = yomu ] || from=../$repo
	git -C "$from" fetch -q origin
	mkdir "$WORK/$repo"
	git -C "$from" archive -o "$WORK/$repo.tar" origin/main
	tar xf "$WORK/$repo.tar" -C "$WORK/$repo"
done
REVISION=$(git rev-parse origin/main)

docker build --target runtime --build-context "kotoba=$WORK/kotoba" \
	--label "org.opencontainers.image.revision=$REVISION" -t yomu-app:latest "$WORK/yomu"
docker save -o "$WORK/image.tar" yomu-app:latest

ssh "$HOST" 'docker tag yomu-app:latest yomu-app:previous'
gzip -1 <"$WORK/image.tar" | ssh "$HOST" 'gunzip | docker load'
ssh "$HOST" "cd ~/projects/yomu && git fetch -q && git merge -q --ff-only $REVISION &&
	docker compose up -d --no-build --wait" </dev/null
