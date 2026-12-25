/*
 * Android 6 (API 23) bionic compatibility shims (freestanding, links ONLY against bionic libc.so).
 * Provides symbols absent from bionic before API 24/26:
 *   - getifaddrs / freeifaddrs  (API 24+)
 *   - __pwrite_chk              (API 24+ FORTIFY_SOURCE)
 */

typedef unsigned int size_t;
typedef int ssize_t;
typedef long long off_t; /* 64-bit file offset on bionic (NDK off_t is 64-bit with _FILE_OFFSET_BITS=64 in libtorrent) */
#define NULL ((void *)0)
#define AF_INET 2
#define AF_INET6 10
#define SOCK_DGRAM 2
#define IFNAMSIZ 16
#define IFF_LOOPBACK 0x8
#define SIOCGIFCONF 0x8912
#define SIOCGIFFLAGS 0x8913
#define SIOCGIFADDR 0x8915
#define SIOCGIFNETMASK 0x891b
#define EINVAL 22

struct in_addr { unsigned int s_addr; };
struct sockaddr { unsigned short sa_family; char sa_data[14]; };
struct sockaddr_in { unsigned short sin_family; unsigned short sin_port; struct in_addr sin_addr; unsigned char sin_zero[8]; };
struct ifreq { char ifr_name[IFNAMSIZ]; union { struct sockaddr ifru_addr; int ifru_flags; char ifru_pad[16]; } ifr_ifru; };
#define ifr_addr ifr_ifru.ifru_addr
#define ifr_flags ifr_ifru.ifru_flags
struct ifconf { int ifc_len; union { char *ifcu_buf; struct ifreq *ifcu_req; } ifc_ifcu; };
#define ifc_buf ifc_ifcu.ifcu_buf
#define ifc_req ifc_ifcu.ifcu_req

extern void *calloc(size_t, size_t);
extern void free(void *);
extern void *memcpy(void *, const void *, size_t);
extern void *memset(void *, int, size_t);
extern size_t strlen(const char *);
extern void abort(void) __attribute__((noreturn));
_Static_assert(sizeof(struct sockaddr) == 16, "sockaddr must be 16 bytes");
_Static_assert(sizeof(struct ifreq) == 32, "ifreq must be 32 bytes on Linux");
_Static_assert(sizeof(off_t) == 8, "off_t must be 64-bit");

struct ifaddrs_entry {
    struct ifaddrs_entry *ifa_next;
    char *ifa_name;
    unsigned int ifa_flags;
    struct sockaddr *ifa_addr;
    struct sockaddr *ifa_netmask;
    struct sockaddr *ifa_dstaddr;
    void *ifa_data;
};

static struct ifaddrs_entry *append_entry(struct ifaddrs_entry **head, struct ifaddrs_entry **tail,
                                          const char *name, unsigned int flags, int family,
                                          const void *addr_bytes, const void *mask_bytes) {
    size_t namelen = strlen(name) + 1;
    size_t sa_len = sizeof(struct sockaddr);
    struct ifaddrs_entry *entry = (struct ifaddrs_entry *)calloc(1, sizeof(struct ifaddrs_entry) + namelen + sa_len * 2);
    if (!entry) return NULL;
    entry->ifa_name = (char *)(entry + 1);
    memcpy(entry->ifa_name, name, namelen);
    entry->ifa_flags = flags;
    entry->ifa_addr = (struct sockaddr *)(entry->ifa_name + namelen);
    entry->ifa_addr->sa_family = family;
    entry->ifa_netmask = (struct sockaddr *)((char *)entry->ifa_addr + sa_len);
    entry->ifa_netmask->sa_family = family;
    if (family == AF_INET) {
        struct sockaddr_in *a = (struct sockaddr_in *)entry->ifa_addr;
        a->sin_family = AF_INET;
        if (addr_bytes) memcpy(&a->sin_addr, addr_bytes, sizeof(struct in_addr));
        struct sockaddr_in *m = (struct sockaddr_in *)entry->ifa_netmask;
        m->sin_family = AF_INET;
        if (mask_bytes) memcpy(&m->sin_addr, mask_bytes, sizeof(struct in_addr));
    }
    entry->ifa_next = NULL;
    if (*tail) (*tail)->ifa_next = entry;
    else *head = entry;
    *tail = entry;
    return entry;
}

/* Direct ARM EABI syscalls (no libc wrappers needed) */
static inline long arm_syscall3(long n, long a, long b, long c) {
    register long r0 __asm__("r0") = a;
    register long r1 __asm__("r1") = b;
    register long r2 __asm__("r2") = c;
    register long r7 __asm__("r7") = n;
    __asm__ volatile("svc #0" : "+r"(r0) : "r"(r1), "r"(r2), "r"(r7) : "memory");
    return r0;
}
#define NR_socket 281
#define NR_ioctl 54
#define NR_close 6
#define NR_read 3
#define NR_openat 322
#define AT_FDCWD -100

int getifaddrs(struct ifaddrs_entry **ifap) {
    if (!ifap) return -1;
    *ifap = NULL;
    struct ifaddrs_entry *head = NULL, *tail = NULL;
    long fd = arm_syscall3(NR_socket, AF_INET, SOCK_DGRAM, 0);
    if (fd < 0) return -1;

    struct ifconf ifc;
    char buf[8192];
    memset(&ifc, 0, sizeof(ifc));
    memset(buf, 0, sizeof(buf));
    ifc.ifc_len = sizeof(buf);
    ifc.ifc_buf = buf;
    if (arm_syscall3(NR_ioctl, fd, SIOCGIFCONF, (long)&ifc) < 0) {
        arm_syscall3(NR_close, fd, 0, 0);
        return -1;
    }
    int count = ifc.ifc_len / (int)sizeof(struct ifreq);
    struct ifreq *reqs = ifc.ifc_req;
    for (int i = 0; i < count; i++) {
        struct ifreq ifr;
        memset(&ifr, 0, sizeof(ifr));
        int k = 0;
        while (k < IFNAMSIZ - 1 && reqs[i].ifr_name[k]) { ifr.ifr_name[k] = reqs[i].ifr_name[k]; k++; }
        if (arm_syscall3(NR_ioctl, fd, SIOCGIFFLAGS, (long)&ifr) < 0) continue;
        unsigned int flags = (unsigned int)ifr.ifr_flags;

        if (arm_syscall3(NR_ioctl, fd, SIOCGIFADDR, (long)&ifr) == 0 && ifr.ifr_addr.sa_family == AF_INET) {
            struct in_addr ip = ((struct sockaddr_in *)&ifr.ifr_addr)->sin_addr;
            struct in_addr mask;
            mask.s_addr = 0;
            if (arm_syscall3(NR_ioctl, fd, SIOCGIFNETMASK, (long)&ifr) == 0)
                mask = ((struct sockaddr_in *)&ifr.ifr_addr)->sin_addr;
            append_entry(&head, &tail, ifr.ifr_name, flags, AF_INET, &ip, &mask);
        }
    }
    arm_syscall3(NR_close, fd, 0, 0);
    *ifap = head;
    return 0;
}

void freeifaddrs(struct ifaddrs_entry *ifa) {
    while (ifa) {
        struct ifaddrs_entry *next = ifa->ifa_next;
        free(ifa);
        ifa = next;
    }
}

extern ssize_t pwrite64(int fd, const void *buf, size_t count, off_t offset);

ssize_t __pwrite_chk(int fd, const void *buf, size_t count, off_t offset, size_t bufsize) {
    if (count > bufsize) abort();
    return pwrite64(fd, buf, count, offset);
}
