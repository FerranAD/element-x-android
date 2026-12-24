"""Receive a synthetic encrypted GIF on a separate disposable Matrix account."""

import logging
from urllib.parse import quote

from nio import AsyncClient, AsyncClientConfig, KeysUploadResponse, RoomEncryptedImage, SyncResponse
from nio.crypto.attachments import decrypt_attachment
from nio.store import SqliteMemoryStore


async def prepare_recipient(server, account, room):
    # Keep session keys in memory and exclude SDK event diagnostics from CI logs.
    logging.getLogger('nio').setLevel(logging.CRITICAL)
    client = AsyncClient(server, config=AsyncClientConfig(store=SqliteMemoryStore))
    client.restore_login(account['user_id'], account['device_id'], account['access_token'])
    try:
        if not isinstance(await client.keys_upload(), KeysUploadResponse):
            raise RuntimeError('Recipient key upload failed')
        if not isinstance(await client.sync(), SyncResponse) or not client.rooms[room].encrypted:
            raise RuntimeError('Recipient did not synchronise the encrypted room')
        return client
    finally:
        await client.close()


async def verify_recipient(client, room, sender, original, download):
    try:
        for _ in range(15):
            sync = await client.sync(timeout=1500)
            if not isinstance(sync, SyncResponse):
                raise RuntimeError('Recipient sync failed')
            joined = sync.rooms.join.get(room)
            if not joined:
                continue
            for event in joined.timeline.events:
                if not isinstance(event, RoomEncryptedImage) or event.sender != sender:
                    continue
                if not event.decrypted or event.mimetype != 'image/gif':
                    raise RuntimeError('Expected a Megolm-encrypted GIF')
                if not event.url.startswith('mxc://localhost/'):
                    raise RuntimeError('Expected media on the disposable homeserver')
                media_id = quote(event.url.removeprefix('mxc://localhost/'), safe='')
                ciphertext = download(media_id, client.access_token)
                image = decrypt_attachment(ciphertext, event.key['k'], event.hashes['sha256'], event.iv)
                if image != original:
                    raise RuntimeError('Received GIF differs from the original')
                print('Independent recipient decrypted the Megolm image and recovered the original GIF bytes.')
                return
        raise RuntimeError('Recipient could not decrypt the GIF event')
    finally:
        await client.close()
