FROM node:24.24.0-bookworm-slim AS build
WORKDIR /src
COPY frontend/package*.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit
COPY frontend/ .
RUN npm run build

FROM nginx:1.30.2-alpine
COPY deploy/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist/ /usr/share/nginx/html/
