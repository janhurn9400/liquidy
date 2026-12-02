#!/usr/bin/env bash
# Publishes site/ to the gh-pages branch (GitHub Pages serves that branch's root: https://janhurn9400.github.io/liquidy/).
# A Pages workflow would need a token with the `workflow` scope; this way a normal push is enough. Run after changing site/.
set -euo pipefail
cd "$(dirname "$0")/../.."
git subtree split --prefix site -b gh-pages-publish >/dev/null
git push -f origin gh-pages-publish:gh-pages
git branch -D gh-pages-publish >/dev/null
echo "published: https://janhurn9400.github.io/liquidy/"
