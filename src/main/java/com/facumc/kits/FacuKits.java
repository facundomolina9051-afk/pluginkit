package com.facumc.kits;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class FacuKits extends JavaPlugin implements CommandExecutor, Listener {

    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private NamespacedKey kitKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        kitKey = new NamespacedKey(this, "nombre_kit");
        getServer().getPluginManager().registerEvents(this, this);
        registrarComando("kit");
        registrarComando("kits");
        registrarComando("crearkit");
        registrarComando("eliminarkit");
        registrarComando("jtkit");
        registrarComando("facukit");
        getLogger().info("FacuKits activado correctamente con panel GUI!");
    }

    private void registrarComando(String nombre) {
        PluginCommand comando = getCommand(nombre);
        if (comando != null) {
            comando.setExecutor(this);
        } else {
            getLogger().warning("El comando '" + nombre + "' no esta registrado en plugin.yml");
        }
    }

    private String obtenerMundoEfectivo(String mundoActual) {
        String mundo = mundoActual.toLowerCase();
        String destino = getConfig().getString("mundos-juntos." + mundo);
        return (destino != null && !destino.isEmpty()) ? destino.toLowerCase() : mundo;
    }

    private void abrirPanelKits(Player player, String mundoEfectivo) {
        ConfigurationSection seccion = getConfig().getConfigurationSection("kits." + mundoEfectivo);
        if (seccion == null || seccion.getKeys(false).isEmpty()) {
            player.sendMessage(Component.text("No hay kits configurados para este mundo (" + mundoEfectivo + ").", NamedTextColor.YELLOW));
            return;
        }

        Set<String> listaKits = seccion.getKeys(false);
        int filas = (int) Math.ceil(listaKits.size() / 9.0);
        int tamano = Math.min(54, Math.max(9, filas * 9));

        Component titulo = Component.text("Kits - " + mundoEfectivo, NamedTextColor.DARK_GRAY);
        Inventory gui = Bukkit.createInventory(null, tamano, titulo);

        Map<String, Long> jugadorCooldowns = cooldowns.get(player.getUniqueId());
        long ahora = System.currentTimeMillis();

        for (String nombreKit : listaKits) {
            String ruta = "kits." + mundoEfectivo + "." + nombreKit;
            List<?> listaCruda = getConfig().getList(ruta + ".items");

            ItemStack icono = new ItemStack(Material.CHEST);
            if (listaCruda != null && !listaCruda.isEmpty() && listaCruda.get(0) instanceof ItemStack primero) {
                icono = primero.clone();
                icono.setAmount(1);
            }

            ItemMeta meta = icono.getItemMeta();
            if (meta != null) {
                meta.displayName(Component.text("Kit " + nombreKit.toUpperCase(), NamedTextColor.GOLD)
                        .decoration(TextDecoration.ITALIC, false));

                List<Component> lore = new ArrayList<>();
                String permiso = "facukits.kit." + mundoEfectivo + "." + nombreKit;
                boolean tienePermiso = player.hasPermission(permiso) || player.hasPermission("facukits.admin");
                String claveCooldown = mundoEfectivo + ":" + nombreKit;

                if (!tienePermiso) {
                    lore.add(Component.text("Estado: Bloqueado (Sin permiso)", NamedTextColor.RED)
                            .decoration(TextDecoration.ITALIC, false));
                } else if (!player.hasPermission("facukits.admin") && jugadorCooldowns != null && jugadorCooldowns.containsKey(claveCooldown) && ahora < jugadorCooldowns.get(claveCooldown)) {
                    long restantes = (jugadorCooldowns.get(claveCooldown) - ahora) / 1000;
                    lore.add(Component.text("En espera: " + restantes + "s restantes", NamedTextColor.YELLOW)
                            .decoration(TextDecoration.ITALIC, false));
                } else {
                    lore.add(Component.text("Estado: Disponible", NamedTextColor.GREEN)
                            .decoration(TextDecoration.ITALIC, false));
                    lore.add(Component.text("Haz clic para reclamar", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false));
                }

                meta.lore(lore);
                meta.getPersistentDataContainer().set(kitKey, PersistentDataType.STRING, nombreKit);
                icono.setItemMeta(meta);
            }

            gui.addItem(icono);
        }

        player.openInventory(gui);
    }

    @EventHandler
    public void alHacerClicEnPanel(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        String tituloPlano = PlainTextComponentSerializer.plainText().serialize(event.getView().title());
        if (!tituloPlano.startsWith("Kits - ")) {
            return;
        }

        event.setCancelled(true);

        ItemStack clicado = event.getCurrentItem();
        if (clicado == null || clicado.getType().isAir() || !clicado.hasItemMeta()) {
            return;
        }

        String nombreKit = clicado.getItemMeta().getPersistentDataContainer().get(kitKey, PersistentDataType.STRING);
        if (nombreKit != null) {
            player.closeInventory();
            reclamarKit(player, nombreKit);
        }
    }

 private void reclamarKit(Player player, String nombreKitInput) {
        String mundoEfectivo = obtenerMundoEfectivo(player.getWorld().getName());
        String nombreKit = nombreKitInput.toLowerCase();
        String ruta = "kits." + mundoEfectivo + "." + nombreKit;

        if (!getConfig().contains(ruta)) {
            player.sendMessage(Component.text("El kit '" + nombreKit + "' no existe en este mundo.", NamedTextColor.RED));
            return;
        }

        String permiso = "facukits.kit." + mundoEfectivo + "." + nombreKit;
        if (!player.hasPermission(permiso) && !player.hasPermission("facukits.admin")) {
            player.sendMessage(Component.text("No tienes permiso para reclamar este kit (" + permiso + ").", NamedTextColor.RED));
            return;
        }

        long cooldownSegundos = getConfig().getLong(ruta + ".cooldown", 0);
        String claveCooldown = mundoEfectivo + ":" + nombreKit;
        Map<String, Long> jugadorCooldowns = cooldowns.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>());

        if (!player.hasPermission("facukits.admin") && jugadorCooldowns.containsKey(claveCooldown)) {
            long finCooldown = jugadorCooldowns.get(claveCooldown);
            long ahora = System.currentTimeMillis();
            if (ahora < finCooldown) {
                long restantes = (finCooldown - ahora) / 1000;
                player.sendMessage(Component.text("Debes esperar " + restantes + " segundos para volver a reclamar este kit.", NamedTextColor.RED));
                return;
            }
        }

        List<?> listaCruda = getConfig().getList(ruta + ".items");
        if (listaCruda != null) {
            for (Object obj : listaCruda) {
                if (obj instanceof ItemStack item) {
                    HashMap<Integer, ItemStack> sobrantes = player.getInventory().addItem(item.clone());
                    for (ItemStack sobrante : sobrantes.values()) {
                        player.getWorld().dropItemNaturally(player.getLocation(), sobrante);
                    }
                }
            }
        }

        if (cooldownSegundos > 0) {
            jugadorCooldowns.put(claveCooldown, System.currentTimeMillis() + (cooldownSegundos * 1000L));
        }

        player.sendMessage(Component.text("Has reclamado el kit " + nombreKit + "!", NamedTextColor.GREEN));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String cmd = command.getName().toLowerCase();

        if (cmd.equals("facukit")) {
            if (!sender.hasPermission("facukits.admin")) {
                sender.sendMessage(Component.text("No tienes permiso para usar este comando.", NamedTextColor.RED));
                return true;
            }

            if (args.length == 0) {
                sender.sendMessage(Component.text("Usos: /facukit reload | /facukit cooldown kit segundos | /facukit reset jugador kit", NamedTextColor.RED));
                return true;
            }

            if (args[0].equalsIgnoreCase("reload")) {
                reloadConfig();
                sender.sendMessage(Component.text("Configuracion de FacuKits recargada correctamente!", NamedTextColor.GREEN));
                return true;
            }

            if (args[0].equalsIgnoreCase("cooldown")) {
                if (args.length < 3 || args.length > 4) {
                    sender.sendMessage(Component.text("Uso: /facukit cooldown kit segundos [mundo]", NamedTextColor.RED));
                    return true;
                }

                String nombreKit = args[1].toLowerCase();
                long nuevosSegundos;
                try {
                    nuevosSegundos = Long.parseLong(args[2]);
                    if (nuevosSegundos < 0) {
                        throw new NumberFormatException();
                    }
                } catch (NumberFormatException e) {
                    sender.sendMessage(Component.text("Los segundos deben ser un numero valido (0 o mayor).", NamedTextColor.RED));
                    return true;
                }

                String mundoObjetivo;
                if (args.length == 4) {
                    mundoObjetivo = obtenerMundoEfectivo(args[3]);
                } else if (sender instanceof Player player) {
                    mundoObjetivo = obtenerMundoEfectivo(player.getWorld().getName());
                } else {
                    sender.sendMessage(Component.text("Desde consola debes poner el mundo.", NamedTextColor.RED));
                    return true;
                }

                String ruta = "kits." + mundoObjetivo + "." + nombreKit;
                if (!getConfig().contains(ruta)) {
                    sender.sendMessage(Component.text("El kit '" + nombreKit + "' no existe en '" + mundoObjetivo + "'.", NamedTextColor.RED));
                    return true;
                }

                getConfig().set(ruta + ".cooldown", nuevosSegundos);
                saveConfig();

                if (nuevosSegundos == 0) {
                    sender.sendMessage(Component.text("Cooldown eliminado del kit " + nombreKit + ".", NamedTextColor.GREEN));
                } else {
                    sender.sendMessage(Component.text("Cooldown del kit " + nombreKit + " cambiado a " + nuevosSegundos + "s.", NamedTextColor.GREEN));
                }
                return true;
            }

            if (args[0].equalsIgnoreCase("reset")) {
                if (args.length < 3 || args.length > 4) {
                    sender.sendMessage(Component.text("Uso: /facukit reset jugador kit [mundo]", NamedTextColor.RED));
                    return true;
                }

                Player objetivo = Bukkit.getPlayerExact(args[1]);
                if (objetivo == null) {
                    sender.sendMessage(Component.text("El jugador '" + args[1] + "' no esta conectado.", NamedTextColor.RED));
                    return true;
                }

                String nombreKit = args[2].toLowerCase();
                String mundoObjetivo = (args.length == 4)
                        ? obtenerMundoEfectivo(args[3])
                        : obtenerMundoEfectivo(objetivo.getWorld().getName());

                String claveCooldown = mundoObjetivo + ":" + nombreKit;
                Map<String, Long> jugadorCooldowns = cooldowns.get(objetivo.getUniqueId());
                if (jugadorCooldowns != null) {
                    jugadorCooldowns.remove(claveCooldown);
                }

                sender.sendMessage(Component.text("Cooldown reiniciado para " + objetivo.getName() + " en el kit " + nombreKit + ".", NamedTextColor.GREEN));
                return true;
            }

            sender.sendMessage(Component.text("Subcomando no reconocido. Usa: reload, cooldown o reset.", NamedTextColor.RED));
            return true;
        }

            if (cmd.equals("eliminarkit")) {
            if (!sender.hasPermission("facukits.admin")) {
                sender.sendMessage(Component.text("No tienes permiso para eliminar kits.", NamedTextColor.RED));
                return true;
            }
            if (args.length < 1 || args.length > 2) {
                sender.sendMessage(Component.text("Uso correcto: /eliminarkit nombre [mundo]", NamedTextColor.RED));
                return true;
            }

            String nombreKit = args[0].toLowerCase();
            String mundoObjetivo;
            if (args.length == 2) {
                mundoObjetivo = obtenerMundoEfectivo(args[1]);
            } else if (sender instanceof Player player) {
                mundoObjetivo = obtenerMundoEfectivo(player.getWorld().getName());
            } else {
                sender.sendMessage(Component.text("Desde consola debes especificar el mundo: /eliminarkit nombre mundo", NamedTextColor.RED));
                return true;
            }

            String ruta = "kits." + mundoObjetivo + "." + nombreKit;
            if (!getConfig().contains(ruta)) {
                sender.sendMessage(Component.text("El kit '" + nombreKit + "' no existe en '" + mundoObjetivo + "'.", NamedTextColor.RED));
                return true;
            }

            getConfig().set(ruta, null);
            saveConfig();

            sender.sendMessage(Component.text("Kit '" + nombreKit + "' eliminado de '" + mundoObjetivo + "' correctamente!", NamedTextColor.GREEN));
            return true;
        }

        if (cmd.equals("jtkit")) {
            if (!sender.hasPermission("facukits.admin")) {
                sender.sendMessage(Component.text("No tienes permiso para usar este comando.", NamedTextColor.RED));
                return true;
            }
            if (args.length != 2) {
                sender.sendMessage(Component.text("Uso correcto: /jtkit mundo_origen mundo_destino", NamedTextColor.RED));
                return true;
            }
            String mundoOrigen = args[0].toLowerCase();
            String mundoDestino = obtenerMundoEfectivo(args[1].toLowerCase());

            if (mundoOrigen.equals(mundoDestino)) {
                sender.sendMessage(Component.text("No puedes juntar un mundo consigo mismo.", NamedTextColor.RED));
                return true;
            }

            getConfig().set("mundos-juntos." + mundoOrigen, mundoDestino);
            saveConfig();

            sender.sendMessage(Component.text("Listo! Kits de " + mundoOrigen + " juntados con " + mundoDestino + ".", NamedTextColor.GREEN));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Este comando solo puede usarse dentro del juego.", NamedTextColor.RED));
            return true;
        }

        String mundoEfectivo = obtenerMundoEfectivo(player.getWorld().getName());

        if (cmd.equals("crearkit")) {
            if (!player.hasPermission("facukits.admin")) {
                player.sendMessage(Component.text("No tienes permiso para crear kits.", NamedTextColor.RED));
                return true;
            }
            if (args.length != 2) {
                player.sendMessage(Component.text("Uso correcto: /crearkit nombre cooldown_segundos", NamedTextColor.RED));
                return true;
            }

            String nombreKit = args[0].toLowerCase();
            long segundos;
            try {
                segundos = Long.parseLong(args[1]);
                if (segundos < 0) {
                    throw new NumberFormatException();
                }
            } catch (NumberFormatException e) {
                player.sendMessage(Component.text("El cooldown debe ser un numero valido en segundos.", NamedTextColor.RED));
                return true;
            }

            List<ItemStack> items = new ArrayList<>();
            for (ItemStack item : player.getInventory().getContents()) {
                if (item != null && !item.getType().isAir()) {
                    items.add(item.clone());
                }
            }

            if (items.isEmpty()) {
                player.sendMessage(Component.text("Tu inventario esta vacio. Agrega items antes de crear el kit.", NamedTextColor.RED));
                return true;
            }

            String ruta = "kits." + mundoEfectivo + "." + nombreKit;
            getConfig().set(ruta + ".cooldown", segundos);
            getConfig().set(ruta + ".items", items);
            saveConfig();

            player.sendMessage(Component.text("Kit " + nombreKit + " creado (" + segundos + "s de espera).", NamedTextColor.GREEN));
            return true;
        }

        if (cmd.equals("kits")) {
            abrirPanelKits(player, mundoEfectivo);
            return true;
        }

        if (cmd.equals("kit")) {
            if (args.length == 0) {
                abrirPanelKits(player, mundoEfectivo);
                return true;
            }
            if (args.length != 1) {
                player.sendMessage(Component.text("Uso correcto: /kit o /kit nombre", NamedTextColor.RED));
                return true;
            }
            String kitElegido = args[0];
            reclamarKit(player, kitElegido);
            return true;
        }

        return false;
    }
}
