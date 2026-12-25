#!/bin/bash
URL="https://sachinnwl.github.io/LABOUR-/"
if [ -d "/Applications/Google Chrome.app" ]; then
  open -na "Google Chrome" --args --app="$URL"
else
  open "$URL"
fi
