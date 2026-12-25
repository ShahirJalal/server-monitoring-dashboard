# ---------- Build Stage ----------
FROM node:20-alpine AS build

WORKDIR /app

COPY package*.json ./

RUN npm install

COPY . .

RUN npm run build

# ---------- Public Stage ----------
# Read-only status page for visitors: GET-only proxy to backend-public, and a
# config.json that turns on public mode. Build it with --target public.
FROM nginx:alpine AS public

COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html

COPY config.public.json /usr/share/nginx/html/config.json

COPY nginx.public.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]

# ---------- Runtime Stage ----------
# Kept last so it stays the default target.
FROM nginx:alpine

COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html

COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]