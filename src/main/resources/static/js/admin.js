(() => {
    const menuToggle = document.querySelector("[data-admin-menu-toggle]");
    const sidebar = document.getElementById("admin-navigation");

    if (menuToggle && sidebar) {
        const closeMenu = () => {
            document.body.classList.remove("admin-nav-open");
            menuToggle.setAttribute("aria-expanded", "false");
        };

        menuToggle.addEventListener("click", () => {
            const isOpen = document.body.classList.toggle("admin-nav-open");
            menuToggle.setAttribute("aria-expanded", String(isOpen));
        });

        sidebar.addEventListener("click", (event) => {
            if (event.target.closest("a")) {
                closeMenu();
            }
        });

        document.addEventListener("keydown", (event) => {
            if (event.key === "Escape") {
                closeMenu();
            }
        });
    }

    document.addEventListener("submit", (event) => {
        const message = event.target.dataset.confirm;
        if (message && !window.confirm(message)) {
            event.preventDefault();
        }
    });
})();
