# Stratum API

- Creates MC Servers
- Lets you manage them via the app: https://github.com/openlyfree/stratum-host
- I hope this is atleast slightly usable
- Don't use this its very insecure and not finished
- Made for Stratum, the minecraft server management app I made

## Setup

1. Clone this repo:
  ```bash
  git clone https://github.com/yourusername/stratum-api.git
  ```
2. Open it in your Java IDE.
3. Build it:
  ```bash
  ./mwnw clean package # or sum like that idk
  ```

## How to use

Send HTTP requests or just use the app

## Endpoints

- `GET /` - List all servers
- `GET /add/{name}/{loader}` - Create a new server
- `GET /del/{name}` - Delete a server
- `GET /run/{name}` - Start a server
- `GET /stop/{name}` - Stop a running server
- `GET /server/{name}` - Get server properties
- `GET /server/{name}/{setting}/{newval}` - Update a server property
- `GET /server/{name}/console` - Get server console output
- `GET /server/{name}/command/{cmdToRun}` - Execute a command on a running server
- The lion doesnt concern himself with http methods other than GET he probably will later tho


## TODO
- Add better config stuff
- Add mods/plugins management
- Make this usable
- Add better authentication
- Get server jars properly
- Add the ability to pick versions
- Organize code better
- Fix the native compiling graalvm thing 
