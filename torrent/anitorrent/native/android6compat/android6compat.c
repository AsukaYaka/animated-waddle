// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.
// Android 6 (API 23) compatibility for the API 24 anitorrent binaries.

#include <arpa/inet.h>
#include <dlfcn.h>
#include <errno.h>
#include <ifaddrs.h>
#include <limits.h>
#include <net/if.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/socket.h>
#include <unistd.h>

// Only use the fallback on Marshmallow. Newer Android releases can restrict
// /proc/net access and must use the platform's interface enumeration.
static pthread_once_t init_once = PTHREAD_ONCE_INIT;
static int (*platform_get)(struct ifaddrs **);
static void (*platform_free)(struct ifaddrs *);

static void find_platform_functions(void) {
    void *libc = dlopen("libc.so", RTLD_NOW | RTLD_LOCAL);
    if (!libc) return;
    platform_get = dlsym(libc, "getifaddrs");
    platform_free = dlsym(libc, "freeifaddrs");
    if (!platform_get || !platform_free) {
        platform_get = NULL;
        platform_free = NULL;
    }
}

// Keep addresses naturally aligned on both 32-bit and 64-bit targets.
struct interface_entry {
    struct ifaddrs link;
    char name[IFNAMSIZ];
    struct sockaddr_storage address;
    struct sockaddr_storage mask;
};

static void release_entries(struct ifaddrs *head) {
    while (head) {
        struct ifaddrs *next = head->ifa_next;
        free(head);
        head = next;
    }
}

static struct interface_entry *add_entry(struct ifaddrs **list, const char *name,
                                         unsigned int flags, int family) {
    struct interface_entry *entry = calloc(1, sizeof(*entry));
    if (!entry) return NULL;
    strlcpy(entry->name, name, sizeof(entry->name));
    entry->link.ifa_name = entry->name;
    entry->link.ifa_flags = flags;
    entry->link.ifa_addr = (struct sockaddr *)&entry->address;
    entry->link.ifa_netmask = (struct sockaddr *)&entry->mask;
    entry->address.ss_family = entry->mask.ss_family = family;
    entry->link.ifa_next = *list;
    *list = &entry->link;
    return entry;
}

static int get_ipv4(int fd, struct ifaddrs **list) {
    struct ifconf conf = {0};
    if (ioctl(fd, SIOCGIFCONF, &conf) < 0) return -1;
    // The list can grow between the sizing and data calls. Leave at least
    // one spare slot so silent kernel truncation can be detected.
    for (;;) {
        if (conf.ifc_len < 0 || conf.ifc_len > INT_MAX - 8 * (int)sizeof(struct ifreq)) {
            errno = EOVERFLOW;
            return -1;
        }
        const int capacity = conf.ifc_len + 8 * (int)sizeof(struct ifreq);
        struct ifreq *rows = malloc(capacity);
        if (!rows) return -1;
        conf.ifc_req = rows;
        conf.ifc_len = capacity;
        if (ioctl(fd, SIOCGIFCONF, &conf) < 0) {
            free(rows);
            return -1;
        }
        if (capacity - conf.ifc_len < (int)sizeof(struct ifreq)) {
            free(rows);
            continue;
        }
        for (size_t i = 0; i < (size_t)conf.ifc_len / sizeof(*rows); ++i) {
            struct ifreq req = rows[i];
            if (req.ifr_addr.sa_family != AF_INET || ioctl(fd, SIOCGIFFLAGS, &req) < 0) continue;
            struct interface_entry *entry = add_entry(list, req.ifr_name, (unsigned short)req.ifr_flags, AF_INET);
            if (!entry) {
                free(rows);
                return -1;
            }
            memcpy(&entry->address, &rows[i].ifr_addr, sizeof(struct sockaddr_in));
            req = rows[i];
            if (ioctl(fd, SIOCGIFNETMASK, &req) == 0) {
                memcpy(&entry->mask, &req.ifr_netmask, sizeof(struct sockaddr_in));
            }
        }
        free(rows);
        return 0;
    }
}

// SIOCGIFCONF only returns IPv4. The Android 6 kernel also lists per-interface
// IPv6 addresses with their prefix lengths and interface indices.
static int get_ipv6(int fd, struct ifaddrs **list) {
    FILE *file = fopen("/proc/net/if_inet6", "r");
    if (!file) return 0; // IPv6 absent or inaccessible on this device.
    char line[256];
    while (fgets(line, sizeof(line), file)) {
        char hex[33], name[IFNAMSIZ];
        unsigned int index, prefix;
        _Static_assert(IFNAMSIZ == 16, "check interface name field width");
        if (sscanf(line, "%32[0-9a-fA-F] %x %x %*x %*x %15s", hex, &index, &prefix, name) != 4 ||
            strlen(hex) != 32 || prefix > 128) continue;
        struct ifreq req = {0};
        strlcpy(req.ifr_name, name, sizeof(req.ifr_name));
        if (ioctl(fd, SIOCGIFFLAGS, &req) < 0) continue;
        struct interface_entry *entry = add_entry(list, name, (unsigned short)req.ifr_flags, AF_INET6);
        if (!entry) {
            fclose(file);
            return -1;
        }
        struct sockaddr_in6 *ip = (struct sockaddr_in6 *)&entry->address;
        struct sockaddr_in6 *mask = (struct sockaddr_in6 *)&entry->mask;
        for (unsigned i = 0; i < 16; ++i) {
            char byte[] = {hex[i * 2], hex[i * 2 + 1], 0};
            ip->sin6_addr.s6_addr[i] = (uint8_t)strtoul(byte, NULL, 16);
            const unsigned bits = prefix > 8 ? 8 : prefix;
            mask->sin6_addr.s6_addr[i] = (uint8_t)(0xffu << (8 - bits));
            prefix -= bits;
        }
        if (IN6_IS_ADDR_LINKLOCAL(&ip->sin6_addr)) ip->sin6_scope_id = index;
    }
    fclose(file);
    return 0;
}

// Export the bionic ABI names without referencing NDK declarations gated on API 24.
int compat_getifaddrs(struct ifaddrs **out) __asm__("getifaddrs");
void compat_freeifaddrs(struct ifaddrs *head) __asm__("freeifaddrs");
ssize_t compat_pwrite(int fd, const void *buf, size_t count, off_t offset, size_t size) __asm__("__pwrite_chk");

int compat_getifaddrs(struct ifaddrs **out) {
    if (!out) {
        errno = EINVAL;
        return -1;
    }
    pthread_once(&init_once, find_platform_functions);
    if (platform_get) return platform_get(out);
    *out = NULL;
    int fd = socket(AF_INET, SOCK_DGRAM | SOCK_CLOEXEC, 0);
    if (fd < 0) return -1;
    int result = get_ipv4(fd, out);
    if (result == 0) result = get_ipv6(fd, out);
    int saved_errno = errno;
    close(fd);
    if (result != 0) {
        release_entries(*out);
        *out = NULL;
        errno = saved_errno;
    }
    return result;
}

void compat_freeifaddrs(struct ifaddrs *head) {
    pthread_once(&init_once, find_platform_functions);
    if (platform_free) platform_free(head);
    else release_entries(head);
}

// __pwrite_chk uses off_t, including the 32-bit ABI (distinct from __pwrite64_chk).
ssize_t compat_pwrite(int fd, const void *buf, size_t count, off_t offset, size_t size) {
    if (count > size || count > SSIZE_MAX) abort();
    return pwrite(fd, buf, count, offset);
}
