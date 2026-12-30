/*
 * This is the source code of tgnet library v. 1.1
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2015-2018.
 */

#ifndef DHPRIME_H
#define DHPRIME_H

#include <stdint.h>
#include <openssl/bn.h>

// Whether p and g from the server fit a Diffie-Hellman exchange (Java's two-step verification and secret chats).
bool isGoodDhPrime(BIGNUM *p, uint32_t g);

#endif
