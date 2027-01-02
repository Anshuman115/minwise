# Connect an AI

With an AI connected, it decides who gets a pass. You bring the service, Minwise brings the questions. Without one, Minwise works too: you [hold a button](features.md#asking-for-a-pass) instead.

## What you need

A service with an OpenAI style address. That is one that answers at `/models` and `/chat/completions`. Most AI services and most servers for a model of your own have one. You need:

- **the address**, which often ends in `/v1`
- **a key**, if the service asks for one

A small, fast model is enough. Each question is a few short messages. The service may charge you for them.

## Set it up

![The Gatekeeper page in Chrome with an address, no key, and the list of models open](chrome-models.webp)

1. Open **Gatekeeper**.
2. Enter the address and the key. On Android, turn on "Let an AI decide" first.
3. Press **Model**. Minwise gets the list from the service. A long list can be searched.
4. Choose a model. Minwise asks it a test question at once and shows the answer.

In Chrome, the browser asks whether Minwise may reach that address. Allow it, or nothing can be sent.

If the service does not list its models, choose "Type a model name".

## A model on your own computer

**From Chrome on the same computer,** use the address of the server, for example `http://localhost:8080/v1`. Many servers refuse requests from browser extensions until you allow them. If yours has a setting for allowed origins, add `chrome-extension://*`.

**From your phone,** `localhost` is the phone itself. Use the address of the computer in your network, for example `http://192.168.1.20:8080/v1`, and let the server accept connections from the network.

Plain `http://` works only for addresses in your own network. For anything else, Minwise asks for `https://`, because the key and the chat could be read on the way.

## When it does not work

| Minwise says | What to do |
| --- | --- |
| The address must start with https:// or http://. | Enter the whole address, with its beginning. |
| Use https:// for this address. | The address is outside your own network. Use its `https://` form. |
| Could not reach the AI service. | Check your connection, the address and that the server runs. For a server of your own, check that it allows the extension. |
| The AI service did not accept the key. | Copy the key again. Look for a space at its end. |
| No models were found at this address. | Add `/v1` to the address, or choose "Type a model name". |
| No answer within 20 seconds. | Choose a faster model. A model on your own computer can need longer for its first answer, so try again. |
| The AI service answered 429, or another number. | That is the service's own error. 429 often means too many requests or no credit left. |
| The model answered in a form Minwise cannot read. | Choose another model. Very small ones do not always keep to the form. |

If the AI cannot be reached while you ask for a pass, nothing opens and what you typed stays. Try again, or turn off "Let an AI decide" and hold the button.

## What the AI gets

Each time you ask: what you write in this chat, the app or site and why it is closed, the day and time, the number of passes it gave you today, your goals, the Gatekeeper's name, strictness and notes, and a random ID for the chat. Nothing about other apps or sites, and no history. [Privacy](../PRIVACY.md) has the rest.

The AI judges what you tell it. It cannot check whether it is true.
