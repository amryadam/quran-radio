# Day-1 minimal non-root placeholder image for quran-radio.
# Replace this stage with a multi-stage production build for your runtime once code exists.
FROM alpine:3.21

RUN adduser -D -u 10001 app
USER app
WORKDIR /app

CMD ["sh", "-c", "echo 'quran-radio placeholder container image'"]

# --- Multi-stage production template (adapt to your build toolchain) ---
# FROM alpine:3.21 AS build
# WORKDIR /workspace
# COPY . .
# RUN ./scripts/build.sh
#
# FROM alpine:3.21 AS runtime
# RUN adduser -D -u 10001 app
# USER app
# WORKDIR /app
# COPY --from=build /workspace/dist/app /app/app
# EXPOSE 8080
# ENTRYPOINT ["/app/app"]
